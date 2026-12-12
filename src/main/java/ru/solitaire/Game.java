package ru.solitaire;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Игровая модель «Косынки». */
public final class Game {
    /** Зерно раздачи. У искусственной тестовой позиции его нет. */
    private final Long seed;
    /** Успешные команды в порядке выполнения, включая отмены и повторы. */
    private final List<String> commands = new ArrayList<>();
    /** Текущее положение карт. */
    private Board board;
    /** Выполненные ходы с последним ходом на вершине. */
    private final Deque<Change> undo = new ArrayDeque<>();
    /** Отменённые ходы в порядке возможного повтора. */
    private final Deque<Change> redo = new ArrayDeque<>();
    /** Журнал ходов, отмен и повторов в хронологическом порядке. */
    private final List<String> events = new ArrayList<>();

    /** Порядок автосбора по рангу, затем по масти. */
    private static final Comparator<HomeCandidate> HOME_ORDER = Comparator
            .comparingInt((HomeCandidate item) -> item.card().rank())
            .thenComparing(item -> item.card().suit());

    /**
     * Доступная для автосбора карта и её источник.
     * @param from индекс столбца или -1 для сброса
     * @param card верхняя карта источника
     */
    private record HomeCandidate(int from, Card card) {}

    /**
     * Снимки поля, позволяющие отменить или повторить ход.
     * @param before положение до хода
     * @param after положение после хода
     * @param description описание выполненного хода
     */
    private record Change(Board before, Board after, String description) {}

    /**
     * Создаёт новую партию со стандартной колодой из 52 карт.
     * @param seed зерно генератора раздачи
     */
    public Game(long seed) {
        this.seed = seed;
        board = new Board(seed);
    }

    /**
     * Начинает партию с независимой копией заданной позиции и пустой историей.
     * @param initialBoard начальное положение карт
     */
    Game(Board initialBoard) {
        seed = null;
        board = new Board(initialBoard);
    }

    /** {@return зерно исходной раздачи}
     * @throws IllegalStateException для позиции, собранной вручную
     */
    public long seed() {
        if (seed == null) throw new IllegalStateException("Нет исходной раздачи");
        return seed;
    }

    /** {@return независимую копию поля для поиска и сохранения} */
    Board copyBoard() {
        return new Board(board);
    }

    /** {@return неизменяемый журнал команд для повтора партии} */
    public List<String> commands() {
        return List.copyOf(commands);
    }

    /**
     * Заново выполняет журнал, восстанавливая в том числе оба стека истории.
     * @param seed зерно исходной раздачи
     * @param commands последовательность успешных команд
     * @return восстановленная партия
     * @throws IllegalArgumentException если команда не могла быть выполнена
     */
    public static Game replay(long seed, List<String> commands) {
        Game game = new Game(seed);
        for (String command : commands) {
            switch (command) {
                case "u" -> {
                    if (!game.undo()) throw new IllegalArgumentException("Лишняя отмена");
                }
                case "r" -> {
                    if (!game.redo()) throw new IllegalArgumentException("Лишний повтор");
                }
                default -> game.play(CommandParser.parse(command.split(" ", -1)));
            }
        }
        return game;
    }

    /**
     * Возвращает число закрытых карт столбца.
     * @param column индекс столбца от 0 до 6
     * @return число закрытых карт
     */
    public int hiddenCount(int column) {
        return board.columns.get(column).hidden;
    }

    /**
     * Даёт снимок открытой части столбца.
     * @param column индекс столбца от 0 до 6
     * @return открытые карты снизу вверх
     */
    public List<Card> visibleCards(int column) {
        var pile = board.columns.get(column);
        return List.copyOf(pile.cards.subList(pile.hidden, pile.cards.size()));
    }

    /**
     * Выполняет команду по правилам текущей позиции.
     * @param move выполняемая команда
     * @return описание хода
     * @throws InvalidMoveException если выполнить команду нельзя
     */
    public String play(Move move) {
        Board next = new Board(board);
        String description = move.apply(next);
        undo.push(new Change(board, next, description));
        redo.clear();
        board = next;
        commands.add(move.command());
        events.add(description);
        return description;
    }

    /** {@return была ли отменена последняя команда} */
    public boolean undo() {
        if (undo.isEmpty()) return false;
        Change change = undo.pop();
        board = change.before();
        redo.push(change);
        commands.add("u");
        events.add("Отмена: " + change.description());
        return true;
    }

    /** {@return была ли повторена последняя отменённая команда} */
    public boolean redo() {
        if (redo.isEmpty()) return false;
        Change change = redo.pop();
        board = change.after();
        undo.push(change);
        commands.add("r");
        events.add("Повтор: " + change.description());
        return true;
    }

    /** {@return неизменяемую копию журнала с начала партии} */
    public List<String> events() {
        return List.copyOf(events);
    }

    /**
     * Собирает доступные карты в дома по возрастанию ранга и масти.
     * Каждый перенос записывается в историю отдельно.
     * @return количество перенесённых карт
     */
    public int autoCollect() {
        int count = 0;
        var next = homeCandidates().min(HOME_ORDER);
        while (next.isPresent()) {
            HomeCandidate item = next.get();
            play(Move.toHome(item.from(), item.card().suit()));
            count++;
            next = homeCandidates().min(HOME_ORDER);
        }
        return count;
    }

    /**
     * Проверяет победу или локальный тупик за полный круг колоды.
     * Перестановка столбца целиком на пустое место не считается продвижением.
     * @return состояние партии
     */
    public Status status() {
        if (board.won()) {
            return Status.WON;
        }
        return homeCandidates().findAny().isPresent() || board.hasTableauTransfer()
                || Stream.concat(board.stock.stream(), board.waste.stream()).anyMatch(this::canUseFromStock)
                ? Status.IN_PROGRESS : Status.DEAD_END;
    }

    /** {@return доступные переносы верхних карт столбцов и сброса в дома} */
    private Stream<HomeCandidate> homeCandidates() {
        return IntStream.range(-1, Board.COLUMNS).mapToObj(index -> new HomeCandidate(index,
                index == -1 ? board.waste.peek() : board.columns.get(index).top()))
                .filter(item -> item.card() != null && board.acceptsHome(item.card()));
    }

    /**
     * Проверяет карту, доступную после прокрутки колоды.
     * @param card рассматриваемая карта
     * @return можно ли перенести её в дом или столбец
     */
    private boolean canUseFromStock(Card card) {
        return board.acceptsHome(card) || board.columns.stream().anyMatch(column -> Board.accepts(column, card));
    }

    /** {@return верхнюю карту сброса либо null} */
    public Card wasteTop() {
        return board.waste.peek();
    }

    /**
     * Возвращает число карт в заданном доме.
     * @param suit масть дома
     * @return количество карт от 0 до 13
     */
    public int homeSize(Card.Suit suit) {
        return board.homes.get(suit.ordinal()).size();
    }

    /** {@return количество карт в колоде} */
    public int stockSize() {
        return board.stock.size();
    }
}
