package ru.solitaire;

import java.io.PrintStream;
import java.util.List;
import java.util.Scanner;

/** Консольное приложение для игры в «Косынку». */
public final class Main {
    /** Список команд и подсказка по нумерации. */
    private static final String HELP = """
            d                       взять карту или вернуть сброс в колоду
            m ИЗ РЯД В              перенести карту или стопку
            w В                     перенести верхнюю карту сброса в столбец
            f ИЗ ДОМ                отправить карту в дом (0 — сброс)
            a                       автосбор
            u / r                   отмена / повтор
            h / q                   помощь / выход
            """;

    /** Закрывает создание экземпляров консольной точки входа. */
    private Main() {}

    /**
     * Запускает интерактивную игру.
     * @param args необязательное зерно раздачи
     */
    public static void main(String[] args) {
        long seed;
        try {
            if (args.length > 1) throw new IllegalArgumentException();
            seed = args.length == 0 ? 42 : Long.parseLong(args[0]);
        } catch (IllegalArgumentException ex) {
            System.err.println("Укажите одно целое число в качестве зерна.");
            return;
        }
        try (Scanner input = new Scanner(System.in)) {
            run(new Game(seed), seed, input, System.out);
        }
    }

    /**
     * Ведёт партию до выхода или окончания ввода.
     * @param game текущая партия
     * @param seed зерно для отображения
     * @param input источник команд
     * @param out поток для поля, подсказок и журнала
     */
    static void run(Game game, long seed, Scanner input, PrintStream out) {
        out.println("Зерно: " + seed);
        out.print(HELP);
        int displayedEvents = 0;
        while (true) {
            showBoard(game, out);
            out.print("> ");
            if (!input.hasNextLine()) return;
            String line = input.nextLine().strip();
            if (line.isEmpty()) continue;
            try {
                String[] words = line.split("\\s+");
                if (!handle(game, words, out)) return;
                List<String> events = game.events();
                events.subList(displayedEvents, events.size()).forEach(out::println);
                displayedEvents = events.size();
            } catch (IllegalArgumentException ex) {
                out.println("Ошибка: " + ex.getMessage());
            }
        }
    }

    /**
     * Разбирает и выполняет одну команду консоли.
     * @param game текущая партия
     * @param words команда и аргументы
     * @param out поток сообщений
     * @return продолжать ли цикл ввода
     */
    private static boolean handle(Game game, String[] words, PrintStream out) {
        String command = words[0];
        int arguments = switch (command) {
            case "d", "a", "u", "r", "h", "q" -> 0;
            case "w" -> 1;
            case "f" -> 2;
            case "m" -> 3;
            default -> throw new IllegalArgumentException("Неизвестная команда. Введите h.");
        };
        if (words.length != arguments + 1) {
            throw new IllegalArgumentException("Неверное число аргументов. Введите h.");
        }
        switch (command) {
            case "q" -> { return false; }
            case "h" -> out.print(HELP);
            case "a" -> {
                if (game.autoCollect() == 0) out.println("Для автосбора нет доступных карт.");
            }
            case "u" -> {
                if (!game.undo()) out.println("Отменять нечего.");
            }
            case "r" -> {
                if (!game.redo()) out.println("Повторять нечего.");
            }
            default -> game.play(parseMove(words));
        }
        return true;
    }

    /**
     * Создаёт команду хода из аргументов консоли.
     * @param words проверенная по числу аргументов команда
     * @return ход с внутренними индексами
     */
    private static Move parseMove(String[] words) {
        return switch (words[0]) {
            case "d" -> Move.draw();
            case "w" -> Move.fromWaste(number(words[1], 1, Board.COLUMNS) - 1);
            case "f" -> Move.toHome(number(words[1], 0, Board.COLUMNS) - 1,
                    Card.Suit.values()[number(words[2], 1, 4) - 1]);
            case "m" -> Move.transfer(number(words[1], 1, Board.COLUMNS) - 1,
                    number(words[2], 1, 52), number(words[3], 1, Board.COLUMNS) - 1);
            default -> throw new AssertionError(words[0]);
        };
    }

    /**
     * Разбирает целое число в заданном диапазоне.
     * @param word введённый аргумент
     * @param min нижняя граница включительно
     * @param max верхняя граница включительно
     * @return числовое значение
     * @throws IllegalArgumentException при ошибке формата или выходе за границы
     */
    private static int number(String word, int min, int max) {
        int value;
        try {
            value = Integer.parseInt(word);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Ожидалось целое число: " + word);
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException("Введите число от " + min + " до " + max);
        }
        return value;
    }

    /**
     * Печатает поле и текущий статус партии.
     * @param game отображаемая партия
     * @param out поток вывода
     */
    private static void showBoard(Game game, PrintStream out) {
        out.println("Колода: " + game.stockSize() + " | Сброс: "
                + (game.wasteTop() == null ? "—" : game.wasteTop()));
        out.print("Дома");
        for (Card.Suit suit : Card.Suit.values()) {
            int rank = game.homeSize(suit);
            out.print(" [" + (suit.ordinal() + 1) + " " + suit.symbol() + ": "
                    + (rank == 0 ? "—" : new Card(suit, rank)) + "]");
        }
        out.println();
        for (int column = 0; column < Board.COLUMNS; column++) {
            out.print((column + 1) + ": ");
            List<Card> cards = game.visibleCards(column);
            for (int row = 1; row <= cards.size(); row++) {
                out.print(cards.get(cards.size() - row) + " ");
            }
            out.println("?? ".repeat(game.hiddenCount(column)));
        }
        out.println(switch (game.status()) {
            case WON -> "Победа! Все четыре дома собраны.";
            case DEAD_END -> "Тупик. Можно отменить ход или выйти.";
            case IN_PROGRESS -> "Партия продолжается.";
        });
    }
}
