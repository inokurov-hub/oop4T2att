package ru.solitaire;

/** Ход, который невозможно выполнить по правилам или в текущей позиции. */
public final class InvalidMoveException extends IllegalArgumentException {
    InvalidMoveException(String message) {
        super(message);
    }
}
