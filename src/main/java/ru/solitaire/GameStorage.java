package ru.solitaire;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Чтение и запись партии в JSON с проверкой журнала по снимку поля. */
public final class GameStorage {
    /** Строгий формат JSON с отступами для чтения человеком. */
    private static final Gson JSON = new GsonBuilder()
            .setStrictness(Strictness.STRICT).setPrettyPrinting().create();

    /**
     * Данные одного сохранения. Объект Long позволяет обнаружить пропущенное зерно.
     * @param version версия формата
     * @param seed зерно раздачи
     * @param commands последовательность действий
     * @param position ожидаемая позиция после последней команды
     */
    private record Save(int version, Long seed, List<String> commands, Position position) {}

    /** Все операции статические. */
    private GameStorage() {}

    /**
     * Сначала записывает временный файл рядом с целевым, затем заменяет сохранение.
     * @param game партия из стандартной раздачи
     * @param path путь к файлу
     * @throws IOException при ошибке записи или попытке заменить посторонний файл
     */
    public static void save(Game game, Path path) throws IOException {
        if (path.toAbsolutePath().getParent() == null || Files.isDirectory(path)) {
            throw new IOException("Укажите файл вместо каталога");
        }
        // Случайная опечатка в пути не должна уничтожить чужой файл.
        if (Files.exists(path) && Files.size(path) > 0) {
            try {
                load(path);
            } catch (IOException ex) {
                throw new IOException("Файл не является сохранением. Укажите другое имя.", ex);
            }
        }
        Save save = new Save(1, game.seed(), game.commands(), Position.of(game.copyBoard()));
        Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "solitaire-", ".tmp");
        try {
            Files.writeString(temporary, JSON.toJson(save));
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Восстанавливает историю по журналу и проверяет каждую карту по снимку.
     * @param path файл сохранения
     * @return новая партия с восстановленными отменой и повтором
     * @throws IOException при ошибке чтения, формата или проверки состояния
     */
    public static Game load(Path path) throws IOException {
        String contents = Files.readString(path);
        Save save;
        try {
            save = JSON.fromJson(contents, Save.class);
        } catch (RuntimeException ex) {
            // Gson также оборачивает ошибки конструктора Card при неверной масти или ранге.
            throw new IOException("Повреждён JSON или карта", ex);
        }
        try {
            if (save == null || save.version() != 1 || save.seed() == null
                    || save.commands() == null || save.commands().contains(null)) {
                throw new IOException("Неверная версия или неполные данные партии");
            }
            Game game = Game.replay(save.seed(), save.commands());
            if (!Position.of(game.copyBoard()).equals(save.position())) {
                throw new IOException("Поле не совпадает с результатом воспроизведения журнала");
            }
            return game;
        } catch (IllegalArgumentException ex) {
            throw new IOException("Повреждён журнал ходов", ex);
        }
    }
}
