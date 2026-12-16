package com.hostyourevent.payment;

public record CreateOrderResult(String orderId, long amountMinor, String currency) {
}
