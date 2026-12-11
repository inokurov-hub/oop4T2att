package ru.solitaire;

/** Общие правила чтения команд из консоли и журнала партии. */
final class CommandParser {
    /** Все операции статические. */
    private CommandParser() {}

    /**
     * Создаёт команду хода из аргументов консоли.
     * @param words команда с аргументами
     * @return ход с внутренними индексами
     */
    static Move parse(String[] words) {
        int arguments = switch (words[0]) {
            case "d" -> 0;
            case "w" -> 1;
            case "f" -> 2;
            case "m" -> 3;
            default -> throw new IllegalArgumentException("Неизвестная команда. Введите h.");
        };
        if (words.length != arguments + 1) {
            throw new IllegalArgumentException("Неверное число аргументов. Введите h.");
        }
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
    static int number(String word, int min, int max) {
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
}
