package ru.solitaire;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

/** Сохранение, загрузка и журнал действий. */
class GameStorageTest {
    /** Отдельная временная папка для каждого теста. */
    @TempDir
    Path folder;

    /** Проверяет запись и чтение партии.
     * @param game исходная игра
     * @return восстановленная копия
     * @throws IOException при ошибке ввода или вывода
     */
    private Game roundTrip(Game game) throws IOException {
        Path path = folder.resolve("моя партия.json");
        GameStorage.save(game, path);
        Game loaded = GameStorage.load(path);
        assertEquals(game.seed(), loaded.seed());
        assertEquals(game.commands(), loaded.commands());
        assertEquals(game.events(), loaded.events());
        assertEquals(Position.of(game.copyBoard()), Position.of(loaded.copyBoard()));
        return loaded;
    }

    /** Новая раздача целиком восстанавливается по отрицательному зерну. */
    @Test
    void savesInitialDealIncludingHiddenCards() throws IOException {
        assertFalse(roundTrip(new Game(Long.MIN_VALUE)).undo());
    }

    /** Порядок карт сохраняется после переворота сброса. */
    @Test
    void restoresDrawOrderAfterRecycle() throws IOException {
        Game game = new Game(11);
        for (int i = 0; i < 29; i++) game.play(Move.draw());
        Game loaded = roundTrip(game);
        for (int i = 0; i < 24; i++) {
            assertEquals(game.play(Move.draw()), loaded.play(Move.draw()));
        }
    }

    /** Загрузка восстанавливает выполненные и отменённые ходы. */
    @Test
    void restoresBothHistoryStacks() throws IOException {
        Game game = new Game(11);
        game.play(Move.draw());
        game.play(Move.draw());
        game.undo();
        game.redo();
        game.undo();
        Game loaded = roundTrip(game);
        assertTrue(loaded.redo());
        assertTrue(loaded.undo());
        assertTrue(loaded.undo());
        assertEquals(24, loaded.stockSize());
    }

    /** Автосбор оставляет отдельные команды, доступные для отмены. */
    @Test
    void autoCollectIsRecordedAsIndividualTransfers() throws IOException {
        Game game = new Game(11);
        assertTrue(game.autoCollect() >= 2);
        assertTrue(game.commands().stream().allMatch(s -> s.startsWith("f ")));
        assertTrue(roundTrip(game).undo());
    }

    /** Недопустимый ход не меняет журнал. */
    @Test
    void failedMoveDoesNotEnterJournal() {
        Game game = new Game(11);
        assertThrows(InvalidMoveException.class, () -> game.play(Move.fromWaste(1)));
        assertTrue(game.commands().isEmpty());
    }

    /** Лишние отмены и ошибочные команды отклоняются. */
    @Test
    void replayRejectsImpossibleHistory() {
        assertThrows(IllegalArgumentException.class, () -> Game.replay(11, List.of("u")));
        assertThrows(IllegalArgumentException.class, () -> Game.replay(11, List.of("d", "r")));
        assertThrows(IllegalArgumentException.class, () -> Game.replay(11, List.of("m 8 1 4")));
    }

    /** Отсутствующий файл приводит к ошибке чтения. */
    @Test
    void rejectsMissingFile() {
        assertThrows(IOException.class, () -> GameStorage.load(folder.resolve("missing.json")));
    }

    /** Неполные данные и некорректный JSON отклоняются. */
    @Test
    void rejectsBrokenJson() throws IOException {
        Path path = folder.resolve("bad.json");
        for (String invalid : List.of("{", "null", "{}", "[]", "{\"seed\": 11}")) {
            Files.writeString(path, invalid);
            assertThrows(IOException.class, () -> GameStorage.load(path));
        }
    }

    /** Подмена зерна обнаруживается при сравнении с полем. */
    @Test
    void rejectsDifferentDealWithSameJournal() throws IOException {
        Path path = folder.resolve("altered.json");
        GameStorage.save(new Game(11), path);
        Files.writeString(path, Files.readString(path).replace("\"seed\": 11", "\"seed\": 12"));
        assertThrows(IOException.class, () -> GameStorage.load(path));
    }

    /** Старое сохранение можно заменить новым. */
    @Test
    void canOverwriteSave() throws IOException {
        Path path = folder.resolve("save.json");
        GameStorage.save(new Game(11), path);
        GameStorage.save(new Game(42), path);
        assertEquals(42, GameStorage.load(path).seed());
    }

    /** После загрузки короткой партии консоль правильно продолжает журнал. */
    @Test
    void loadingShorterJournalResetsConsoleAndKeepsPlaying() {
        Path path = folder.resolve("с пробелами.json");
        String commands = "d\nsave " + path + "\nd\nload " + path + "\nu\nreplay " + path + "\nq";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Main.run(new Game(11), 11, new Scanner(commands), new PrintStream(output));
        String text = output.toString();
        assertFalse(text.contains("Ошибка"), text);
        assertTrue(text.contains("Отмена: Из колоды"));
        assertTrue(text.contains("действий: 1"));
    }

    /** Последний ход можно повторить и выиграть после загрузки. */
    @Test
    void winningGameWithPendingRedoSurvivesSave() throws IOException {
        Game game = new Game(11);
        Solver.solve(game, 180, 2000).moves().forEach(game::play);
        assertEquals(Status.WON, game.status());
        assertTrue(game.undo());
        Game loaded = roundTrip(game);
        assertEquals(Status.IN_PROGRESS, loaded.status());
        assertTrue(loaded.redo());
        assertEquals(Status.WON, loaded.status());
        assertEquals(Status.WON, roundTrip(loaded).status());
    }

    /** Недопустимый ранг карты обрабатывается как ошибка файла. */
    @Test
    void invalidRankIsReportedAsFileError() throws IOException {
        Path path = folder.resolve("bad-card.json");
        GameStorage.save(new Game(11), path);
        Files.writeString(path, Files.readString(path).replaceFirst("\"rank\": [0-9]+", "\"rank\": 99"));
        assertThrows(IOException.class, () -> GameStorage.load(path));
    }

    /** Ошибка чтения не меняет активную партию. */
    @Test
    void badLoadDoesNotReplaceCurrentGame() {
        Game game = new Game(11);
        String commands = "d\nload " + folder.resolve("missing.json") + "\nu\nq";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Main.run(game, 11, new Scanner(commands), new PrintStream(output));
        assertTrue(output.toString().contains("Ошибка"));
        assertEquals(List.of("d", "u"), game.commands());
    }

    /** Команда сохранения оставляет посторонние файлы без изменений. */
    @Test
    void protectsUnrelatedFiles() throws IOException {
        for (String name : List.of("pom.xml", "settings.json")) {
            Path file = folder.resolve(name);
            Files.writeString(file, "{}");
            assertThrows(IOException.class, () -> GameStorage.save(new Game(11), file));
            assertEquals("{}", Files.readString(file));
        }
    }

    /** Новый ход после отмены удаляет старую ветку и при загрузке. */
    @Test
    void replayAfterNewMoveDiscardsOldRedo() throws IOException {
        Game game = new Game(11);
        game.play(Move.draw());
        game.undo();
        game.autoCollect();
        assertFalse(roundTrip(game).redo());
    }

    /** Испорченная команда отклоняется даже при корректном поле. */
    @Test
    void rejectsTamperedJournalEvenWithValidSnapshot() throws IOException {
        Path path = folder.resolve("bad-history.json");
        Game game = new Game(11);
        game.play(Move.draw());
        GameStorage.save(game, path);
        Files.writeString(path, Files.readString(path).replace("\"d\"", "\"u\""));
        assertThrows(IOException.class, () -> GameStorage.load(path));
    }

    /** Новые сохранения содержат только зерно, журнал и снимок поля. */
    @Test
    void savesOnlyGameData() throws IOException {
        Path path = folder.resolve("game.json");
        GameStorage.save(new Game(11), path);
        var json = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        assertEquals(java.util.Set.of("seed", "commands", "position"), json.keySet());
    }

    /** Старые файлы с дополнительным полем загружаются вместе с историей. */
    @Test
    void loadsPreviousFormat() throws IOException {
        Path path = folder.resolve("old.json");
        Game game = Game.replay(11, List.of("d", "u"));
        GameStorage.save(game, path);
        String data = Files.readString(path);
        Files.writeString(path, "{\"version\": 1," + data.substring(1));
        Game loaded = GameStorage.load(path);
        assertEquals(game.commands(), loaded.commands());
        assertTrue(loaded.redo());
        assertEquals(23, loaded.stockSize());
    }
}
