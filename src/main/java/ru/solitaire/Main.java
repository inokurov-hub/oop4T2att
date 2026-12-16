package ru.solitaire;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.ExecutionException;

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
            save ФАЙЛ               сохранить партию в JSON
            load ФАЙЛ               восстановить партию из JSON
            replay ФАЙЛ             повторить журнал, сверить поле и показать ход партии
            solve ГЛУБИНА [ЛИМИТ]   найти решение, по умолчанию до 50000 позиций
            stats N ГЛУБИНА [ЛИМИТ] проверить зерна от 1 до N, до 2000 позиций на партию
            benchmark N ГЛУБИНА ПОТОКИ [ЛИМИТ]  сравнить два запуска, по умолчанию 2000 позиций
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
        while (true) {
            showBoard(game, out);
            out.print("> ");
            if (!input.hasNextLine()) return;
            String line = input.nextLine().strip();
            if (line.isEmpty()) continue;
            try {
                String[] parts = line.split("\\s+", 2);
                if (parts[0].equals("save") || parts[0].equals("load") || parts[0].equals("replay")) {
                    if (parts.length != 2) throw new IllegalArgumentException("Укажите имя файла");
                    Path file = Path.of(parts[1]);
                    if (parts[0].equals("save")) {
                        GameStorage.save(game, file);
                        out.println("Игра сохранена в " + file);
                    } else {
                        game = GameStorage.load(file);
                        if (parts[0].equals("replay")) game.events().forEach(out::println);
                        out.println("Партия восстановлена. Зерно: " + game.seed()
                                + ", действий: " + game.commands().size());
                    }
                    continue;
                }
                int displayedEvents = game.events().size();
                if (!handle(game, line.split("\\s+"), out)) return;
                List<String> events = game.events();
                events.subList(displayedEvents, events.size()).forEach(out::println);
            } catch (IllegalArgumentException | IOException | ExecutionException ex) {
                out.println("Ошибка: " + ex.getMessage());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                out.println("Выполнение прервано.");
                return;
            }
        }
    }

    /**
     * Разбирает и выполняет команду, которая не заменяет текущую партию.
     * @param game текущая партия
     * @param words команда и аргументы
     * @param out поток сообщений
     * @return продолжать ли цикл ввода
     * @throws InterruptedException при прерывании эксперимента
     * @throws ExecutionException при ошибке в рабочем потоке
     */
    private static boolean handle(Game game, String[] words, PrintStream out)
            throws InterruptedException, ExecutionException {
        String command = words[0];
        int required = switch (command) {
            case "a", "u", "r", "h", "q" -> 0;
            case "solve" -> 1;
            case "stats" -> 2;
            case "benchmark" -> 3;
            default -> -1;
        };
        if (required == -1) {
            game.play(CommandParser.parse(words));
            return true;
        }
        int arguments = words.length - 1;
        boolean optionalLimit = required > 0 && arguments == required + 1;
        if (arguments != required && !optionalLimit) {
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
            case "solve" -> {
                int depth = CommandParser.number(words[1], 0, Solver.MAX_DEPTH);
                int limit = optionalLimit ? CommandParser.number(words[2], 1, 200000) : 50000;
                Solver.Result result = Solver.solve(game, depth, limit);
                out.println("Проверено позиций: " + result.visited());
                switch (result.outcome()) {
                    case SOLVED -> {
                        out.println("Решение найдено. Ходов: " + result.moves().size());
                        result.moves().forEach(move -> out.println(move.command()));
                    }
                    case LIMIT -> out.println("Достигнут лимит. Решение пока не найдено.");
                    case EXHAUSTED -> out.println("Варианты исчерпаны. Решения нет.");
                }
            }
            case "stats", "benchmark" -> {
                int games = CommandParser.number(words[1], 1, 100000);
                int depth = CommandParser.number(words[2], 0, Solver.MAX_DEPTH);
                int threads = command.equals("benchmark") ? CommandParser.number(words[3], 1, Simulation.MAX_THREADS) : 0;
                int limit = optionalLimit ? CommandParser.number(words[arguments], 1, 50000) : 2000;
                experiment(new Simulation(games, depth, limit), threads, out);
            }
        }
        return true;
    }

    /**
     * Сравнивает запуски на одних и тех же зернах.
     * @param simulation параметры опыта
     * @param threads число потоков или 0 для одного последовательного запуска
     * @param out поток вывода
     * @throws InterruptedException при прерывании эксперимента
     * @throws ExecutionException при ошибке в рабочем потоке
     */
    private static void experiment(Simulation simulation, int threads, PrintStream out)
            throws InterruptedException, ExecutionException {
        out.println("Последовательный запуск");
        Simulation.Result first = simulation.sequential();
        printResult(first, out);
        if (threads == 0) return;

        out.println("Параллельный запуск, потоков: " + threads);
        Simulation.Result second = simulation.parallel(threads);
        printResult(second, out);
        if (first.outcomes().equals(second.outcomes())) {
            out.println("Результаты совпадают для каждого зерна.");
            out.printf("Ускорение: %.2f раза%n", (double) first.nanos() / second.nanos());
        } else {
            out.println("Ошибка: результаты различаются.");
        }
    }

    /**
     * Печатает долю найденных решений и причины остановки.
     * @param result итоги одного запуска
     * @param out поток вывода
     */
    private static void printResult(Simulation.Result result, PrintStream out) {
        out.printf("Решено: %d из %d (%.2f%%). Исчерпаны варианты: %d. Лимит: %d. Время: %.3f с%n",
                result.count(Solver.Outcome.SOLVED), result.outcomes().size(), result.percentage(),
                result.count(Solver.Outcome.EXHAUSTED), result.count(Solver.Outcome.LIMIT),
                result.nanos() / 1_000_000_000.0);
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
