package com.hostyourevent.payment;

public record CreateOrderRequest(long amountMinor, String currency, String receipt) {
}
