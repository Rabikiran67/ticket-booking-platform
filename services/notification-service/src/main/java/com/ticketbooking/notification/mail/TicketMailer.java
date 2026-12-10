package com.ticketbooking.notification.mail;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.ticketbooking.events.BookingCancelled;
import com.ticketbooking.events.BookingConfirmed;
import com.ticketbooking.events.BookingExpired;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Service
public class TicketMailer {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter SHOW_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a z");

    private final NotificationRepository notifications;
    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;
    private final String from;

    public TicketMailer(
            NotificationRepository notifications,
            JavaMailSender mailSender,
            SpringTemplateEngine templateEngine,
            @Value("${app.mail.from}") String from) {
        this.notifications = notifications;
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.from = from;
    }

    public void deliver(Object event) {
        if (event instanceof BookingConfirmed confirmed) {
            sendOnce(confirmed.eventId(), confirmed.bookingId(), confirmed.eventType(), confirmed.userEmail(),
                    () -> sendTicket(confirmed));
            return;
        }
        if (event instanceof BookingCancelled cancelled) {
            sendOnce(cancelled.eventId(), cancelled.bookingId(), cancelled.eventType(), cancelled.userEmail(),
                    () -> sendPlain(cancelled.userEmail(), "Booking cancelled", plain(
                            cancelled.eventTitle(), cancelled.showStartTime(), cancelled.reason(), cancelled.refundExpected())));
            return;
        }
        if (event instanceof BookingExpired expired) {
            sendOnce(expired.eventId(), expired.bookingId(), expired.eventType(), expired.userEmail(),
                    () -> sendPlain(expired.userEmail(), "Booking expired", plain(
                            expired.eventTitle(), expired.showStartTime(), expired.reason(), expired.refundExpected())));
        }
    }

    private void sendOnce(UUID eventId, UUID bookingId, String type, String recipient, Runnable send) {
        if (notifications.existsByEventId(eventId)) {
            return;
        }
        send.run();
        try {
            notifications.saveAndFlush(NotificationRecord.sent(eventId, bookingId, type, recipient));
        } catch (DataIntegrityViolationException exception) {
            // A concurrent delivery already recorded this event.
        }
    }

    private void sendTicket(BookingConfirmed event) {
        Context context = new Context();
        context.setVariable("eventTitle", event.eventTitle());
        context.setVariable("venueName", event.venueName());
        context.setVariable("screenName", event.screenName());
        context.setVariable("showTime", SHOW_TIME.format(event.showStartTime().atZoneSameInstant(INDIA)));
        context.setVariable("seats", event.seats());
        context.setVariable("totalAmount", event.totalAmount());
        context.setVariable("bookingId", event.bookingId());
        String html = templateEngine.process("ticket", context);
        byte[] qr = qr(event.ticketToken());
        send(event.userEmail(), "Your ticket", html, true, qr, "ticket-" + event.bookingId() + ".png");
    }

    private void sendPlain(String to, String subject, String body) {
        send(to, subject, body, false, null, null);
    }

    private void send(String to, String subject, String body, boolean html, byte[] qr, String attachmentName) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, qr != null, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, html);
            if (qr != null) {
                helper.addInline("qr", new ByteArrayResource(qr), "image/png");
                helper.addAttachment(attachmentName, new ByteArrayResource(qr), "image/png");
            }
            mailSender.send(message);
        } catch (Exception exception) {
            throw new IllegalStateException("Email could not be sent", exception);
        }
    }

    private static String plain(String title, java.time.OffsetDateTime showStart, String reason, boolean refundExpected) {
        String when = SHOW_TIME.format(showStart.atZoneSameInstant(INDIA));
        String refund = refundExpected ? "A refund is on its way." : "No refund is expected.";
        return "Your booking for " + title + " at " + when + " is no longer active. " + reason + " " + refund;
    }

    private static byte[] qr(String text) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 320, 320);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("QR code could not be written", exception);
        }
    }
}
