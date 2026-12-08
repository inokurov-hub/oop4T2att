package ru.solitaire;

import java.util.Objects;

/**
 * Карта стандартной колоды. Видимость карты задаётся её положением на поле.
 * @param suit масть карты
 * @param rank числовое достоинство от 1 (туз) до 13 (король)
 */
public record Card(Suit suit, int rank) {
    /**
     * Проверяет масть и диапазон достоинства.
     * @param suit масть карты
     * @param rank числовое достоинство
     */
    public Card {
        Objects.requireNonNull(suit, "Масть");
        if (rank < 1 || rank > 13) {
            throw new IllegalArgumentException("Достоинство должно быть от 1 до 13");
        }
    }

    /** Масти в порядке червы, бубны, трефы, пики. */
    public enum Suit {
        /** Червы. */
        HEARTS("♥", true),
        /** Бубны. */
        DIAMONDS("♦", true),
        /** Трефы. */
        CLUBS("♣", false),
        /** Пики. */
        SPADES("♠", false);

        /** Знак масти для вывода карт и домов. */
        private final String symbol;
        /** Признак красной масти для правил чередования. */
        private final boolean red;

        /**
         * Задаёт обозначение и цвет масти.
         * @param symbol знак масти
         * @param red признак красной масти
         */
        Suit(String symbol, boolean red) {
            this.symbol = symbol;
            this.red = red;
        }

        /** {@return печатный знак масти} */
        String symbol() {
            return symbol;
        }

        /** {@return красная ли масть} */
        public boolean isRed() {
            return red;
        }
    }

    /** {@return краткое обозначение достоинства и масти} */
    @Override
    public String toString() {
        String name = switch (rank) {
            case 1 -> "A";
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            default -> Integer.toString(rank);
        };
        return name + suit.symbol;
    }
}
