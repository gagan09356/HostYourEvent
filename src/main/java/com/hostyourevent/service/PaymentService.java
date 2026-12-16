package com.hostyourevent.service;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.BookingResponse;
import com.hostyourevent.dtos.ConfirmPaymentRequest;
import com.hostyourevent.dtos.InitiatePaymentResponse;
import com.hostyourevent.entity.Booking;
import com.hostyourevent.entity.BookingStatus;
import com.hostyourevent.entity.Hall;
import com.hostyourevent.entity.Payment;
import com.hostyourevent.entity.PaymentStatus;
import com.hostyourevent.entity.Pricing;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.payment.CreateOrderRequest;
import com.hostyourevent.payment.CreateOrderResult;
import com.hostyourevent.payment.PaymentGateway;
import com.hostyourevent.payment.VerifyPaymentSignatureRequest;
import com.hostyourevent.payment.WebhookPaymentEvent;
import com.hostyourevent.repository.PaymentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class PaymentService {

    private static final String CURRENCY = "INR";

    private final BookingService bookingService;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;

    public PaymentService(
            BookingService bookingService,
            PaymentRepository paymentRepository,
            PaymentGateway paymentGateway) {
        this.bookingService = bookingService;
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public InitiatePaymentResponse initiate(UserPrincipal principal, Long bookingId) {
        Booking booking = bookingService.loadDetailed(bookingId);
        bookingService.assertIsBooker(principal, booking);

        if (booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Payment can only be initiated for ACCEPTED bookings");
        }

        Payment existing = booking.getPayment();
        if (existing != null && existing.getStatus() == PaymentStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "Booking is already paid");
        }
        if (existing != null
                && existing.getStatus() == PaymentStatus.CREATED
                && StringUtils.hasText(existing.getProviderOrderId())) {
            long amountPaise = toPaise(existing.getAmount());
            return new InitiatePaymentResponse(
                    paymentGateway.getProvider(),
                    paymentGateway.getPublicClientKey(),
                    existing.getProviderOrderId(),
                    existing.getAmount(),
                    amountPaise,
                    existing.getCurrency(),
                    booking.getId());
        }

        BigDecimal amount = sumHallPricing(booking);
        long amountPaise = toPaise(amount);
        String receipt = "booking_" + booking.getId();
        CreateOrderResult order = paymentGateway.createOrder(
                new CreateOrderRequest(amountPaise, CURRENCY, receipt));

        Payment payment = existing != null ? existing : new Payment();
        payment.setBooking(booking);
        payment.setAmount(amount);
        payment.setCurrency(CURRENCY);
        payment.setProvider(paymentGateway.getProvider());
        payment.setProviderOrderId(order.orderId());
        payment.setProviderPaymentId(null);
        payment.setProviderSignature(null);
        payment.setStatus(PaymentStatus.CREATED);
        paymentRepository.save(payment);
        booking.setPayment(payment);

        return new InitiatePaymentResponse(
                paymentGateway.getProvider(),
                paymentGateway.getPublicClientKey(),
                order.orderId(),
                amount,
                amountPaise,
                CURRENCY,
                booking.getId());
    }

    @Transactional
    public BookingResponse confirm(UserPrincipal principal, Long bookingId, ConfirmPaymentRequest request) {
        Booking booking = bookingService.loadDetailed(bookingId);
        bookingService.assertIsBooker(principal, booking);

        if (booking.getStatus() == BookingStatus.CONFIRMED
                && booking.getPayment() != null
                && booking.getPayment().getStatus() == PaymentStatus.PAID
                && request.getPaymentId().equals(booking.getPayment().getProviderPaymentId())) {
            return bookingService.toResponse(booking);
        }

        if (booking.getStatus() != BookingStatus.ACCEPTED && booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "Booking is not payable in its current status");
        }

        Payment payment = booking.getPayment();
        if (payment == null || !StringUtils.hasText(payment.getProviderOrderId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment has not been initiated");
        }
        if (!payment.getProviderOrderId().equals(request.getOrderId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Order id does not match booking payment");
        }

        boolean valid = paymentGateway.verifyPaymentSignature(
                new VerifyPaymentSignatureRequest(
                        request.getOrderId(),
                        request.getPaymentId(),
                        request.getSignature()));
        if (!valid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid payment signature");
        }

        markPaid(booking, payment, request.getPaymentId(), request.getSignature());
        return bookingService.toResponse(booking);
    }

    @Transactional
    public void handleWebhook(String payload, String signatureHeader) {
        if (!StringUtils.hasText(signatureHeader)
                || !paymentGateway.verifyWebhookSignature(payload, signatureHeader)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid webhook signature");
        }

        paymentGateway.parseWebhookPayload(payload).ifPresent(this::applyWebhookEvent);
    }

    private void applyWebhookEvent(WebhookPaymentEvent event) {
        paymentRepository.findDetailedByProviderOrderId(event.orderId()).ifPresent(payment -> {
            Booking booking = payment.getBooking();
            if (payment.getStatus() == PaymentStatus.PAID && booking.getStatus() == BookingStatus.CONFIRMED) {
                return;
            }
            if (booking.getStatus() != BookingStatus.ACCEPTED && booking.getStatus() != BookingStatus.CONFIRMED) {
                return;
            }
            markPaid(booking, payment, event.paymentId(), null);
        });
    }

    private void markPaid(Booking booking, Payment payment, String paymentId, String signature) {
        payment.setStatus(PaymentStatus.PAID);
        if (StringUtils.hasText(paymentId)) {
            payment.setProviderPaymentId(paymentId);
        }
        if (StringUtils.hasText(signature)) {
            payment.setProviderSignature(signature);
        }
        booking.setStatus(BookingStatus.CONFIRMED);
    }

    private BigDecimal sumHallPricing(Booking booking) {
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (Hall hall : booking.getHalls()) {
            Pricing pricing = hall.getPricing();
            if (pricing == null || pricing.getAmount() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Hall pricing is missing for hall " + hall.getId());
            }
            if (!CURRENCY.equalsIgnoreCase(pricing.getCurrency())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported pricing currency");
            }
            total = total.add(pricing.getAmount());
        }
        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payable amount must be greater than zero");
        }
        return total;
    }

    private long toPaise(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
