package com.dada.hrm.service;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.TicketFollowUp;

@Service
public class NotificationService {
    // This service sends ticket messages to email, WhatsApp, and SMS.
    // If sending fails, it returns false instead of stopping ticket creation.
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final RestClient restClient;
    private final boolean mailEnabled;
    private final String mailFrom;
    private final String ticketEventsTo;
    private final String closureEventsTo;
    private final String warrantyCompanyFallbackTo;
    private final boolean whatsappEnabled;
    private final String whatsappApiUrl;
    private final String whatsappPhoneNumberId;
    private final String whatsappAccessToken;
    private final boolean smsEnabled;
    private final String smsApiUrl;
    private final String smsApiKey;
    private final String smsSenderId;

    public NotificationService(ObjectProvider<JavaMailSender> mailSenderProvider, RestClient.Builder restClientBuilder,
            @Value("${app.mail.enabled:false}") boolean mailEnabled,
            @Value("${app.mail.from:no-reply@electronics-service.local}") String mailFrom,
            @Value("${app.mail.ticket-events-to:}") String ticketEventsTo,
            @Value("${app.mail.closure-events-to:}") String closureEventsTo,
            @Value("${app.mail.warranty-company-to:}") String warrantyCompanyFallbackTo,
            @Value("${app.whatsapp.enabled:false}") boolean whatsappEnabled,
            @Value("${app.whatsapp.api-url:https://graph.facebook.com/v20.0}") String whatsappApiUrl,
            @Value("${app.whatsapp.phone-number-id:}") String whatsappPhoneNumberId,
            @Value("${app.whatsapp.access-token:}") String whatsappAccessToken,
            @Value("${app.sms.enabled:false}") boolean smsEnabled,
            @Value("${app.sms.api-url:}") String smsApiUrl,
            @Value("${app.sms.api-key:}") String smsApiKey,
            @Value("${app.sms.sender-id:ElectronicsDesk}") String smsSenderId) {
        this.mailSenderProvider = mailSenderProvider;
        this.restClient = restClientBuilder.build();
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
        this.ticketEventsTo = ticketEventsTo;
        this.closureEventsTo = closureEventsTo;
        this.warrantyCompanyFallbackTo = warrantyCompanyFallbackTo;
        this.whatsappEnabled = whatsappEnabled;
        this.whatsappApiUrl = whatsappApiUrl;
        this.whatsappPhoneNumberId = whatsappPhoneNumberId;
        this.whatsappAccessToken = whatsappAccessToken;
        this.smsEnabled = smsEnabled;
        this.smsApiUrl = smsApiUrl;
        this.smsApiKey = smsApiKey;
        this.smsSenderId = smsSenderId;
    }

    public void notifyTicketRaised(ServiceTicket ticket, String closureOtp) {
        // Customer receives the resolve OTP when the ticket is raised.
        // This makes the customer the final approval person for resolution.
        String message = messageFor(ticket, "raised")
                + "\n\nResolve OTP: " + closureOtp
                + "\nShare this OTP with the technician only after the service is completed.";
        boolean customerMailSent = sendEmailTo(ticket.getCustomerEmail(), "Service ticket raised #" + safeTicketId(ticket), message);
        sendEmailTo(ticketEventsTo, "Service ticket raised #" + safeTicketId(ticket), internalMessageFor(ticket, "raised"));
        notifyWarrantyCompanyIfNeeded(ticket);
        ticket.setEmailNotificationSent(customerMailSent);
        ticket.setWhatsappNotificationSent(sendWhatsapp(ticket, message));
        ticket.setSmsNotificationSent(sendSms(ticket, message));
    }

    public void notifyTicketAssigned(ServiceTicket ticket) {
        String message = messageFor(ticket, "assigned to " + technicianName(ticket));
        ticket.setEmailNotificationSent(ticket.isEmailNotificationSent()
                || sendEmailTo(ticket.getCustomerEmail(), "Service ticket assigned #" + safeTicketId(ticket), message));
        ticket.setWhatsappNotificationSent(ticket.isWhatsappNotificationSent()
                || sendWhatsapp(ticket, message));
        ticket.setSmsNotificationSent(ticket.isSmsNotificationSent()
                || sendSms(ticket, message));
    }

    public void notifyTicketStarted(ServiceTicket ticket) {
        String customerMessage = messageFor(ticket, "started by " + technicianName(ticket));
        String employeeMessage = employeeStatusMessageFor(ticket, "started by " + technicianName(ticket));
        sendEmailTo(ticket.getCustomerEmail(), "Service ticket started #" + safeTicketId(ticket), customerMessage);
        sendEmailTo(raisedByEmail(ticket), "Service ticket started #" + safeTicketId(ticket), employeeMessage);
        sendEmailTo(ticketEventsTo, "Service ticket started #" + safeTicketId(ticket), internalMessageFor(ticket, "started by " + technicianName(ticket)));
        ticket.setSmsNotificationSent(ticket.isSmsNotificationSent()
                || sendSms(ticket, customerMessage));
        notifyWarrantyCompanyIfNeeded(ticket);
    }

    public void notifyTicketClosed(ServiceTicket ticket) {
        String message = messageFor(ticket, "resolved");
        ticket.setEmailNotificationSent(ticket.isEmailNotificationSent()
                || sendEmailTo(ticket.getCustomerEmail(), "Service ticket resolved #" + safeTicketId(ticket), message));
        sendEmailTo(raisedByEmail(ticket), "Service ticket resolved #" + safeTicketId(ticket), employeeStatusMessageFor(ticket, "resolved"));
        sendEmailTo(closureEventsTo, "Service ticket resolved #" + safeTicketId(ticket), internalMessageFor(ticket, "resolved"));
        ticket.setWhatsappNotificationSent(ticket.isWhatsappNotificationSent()
                || sendWhatsapp(ticket, message));
        ticket.setSmsNotificationSent(ticket.isSmsNotificationSent()
                || sendSms(ticket, message));
    }

    public void notifyMissedVisitFollowUp(ServiceTicket ticket, TicketFollowUp followUp) {
        // This automation is internal: it reminds the assigned technician and informs the employee
        // who raised the ticket that the expected visit date is missed.
        String subject = "Missed visit follow-up #" + safeTicketId(ticket);
        String body = "Automatic follow-up " + followUp.getFollowUpNumber() + " created for ticket #"
                + safeTicketId(ticket) + ".\n\n"
                + "Customer: " + ticket.getCustomerName() + "\n"
                + "Phone: " + ticket.getCustomerPhone() + "\n"
                + "Product: " + ticket.getProductName() + "\n"
                + "Technician: " + technicianName(ticket) + "\n"
                + "Expected visit date: " + ticket.getExpectedVisitDate() + "\n"
                + "Current status: " + ticket.getStatus() + "\n\n"
                + "Action needed: call the technician, update the follow-up notes, or assign a new technician.";
        sendEmailTo(raisedByEmail(ticket), subject, body);
        sendEmailTo(technicianEmail(ticket), subject, body);
        sendEmailTo(ticketEventsTo, subject, body);
    }

    public void notifyWarrantyCompany(ServiceTicket ticket) {
        notifyWarrantyCompanyIfNeeded(ticket);
    }

    private void notifyWarrantyCompanyIfNeeded(ServiceTicket ticket) {
        // Warranty tickets need one extra automation: inform the warranty company also.
        if (!"WARRANTY".equalsIgnoreCase(ticket.getServiceCategory()) || ticket.isWarrantyCompanyNotified()) {
            return;
        }
        String recipient = hasText(ticket.getWarrantyCompanyEmail())
                ? ticket.getWarrantyCompanyEmail()
                : warrantyCompanyFallbackTo;
        boolean sent = sendEmailTo(recipient, "Warranty claim service request #" + safeTicketId(ticket),
                warrantyCompanyMessageFor(ticket));
        ticket.setWarrantyCompanyNotified(sent);
    }

    private boolean sendEmailTo(String recipient, String subject, String body) {
        // Email is optional. If SMTP is disabled or fails, the ticket still saves.
        if (!mailEnabled || !hasText(recipient)) {
            return false;
        }
        try {
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (mailSender == null) {
                return false;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom);
            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private boolean sendWhatsapp(ServiceTicket ticket, String body) {
        // WhatsApp is ready for Meta Cloud API credentials.
        // Keep app.whatsapp.enabled=false until the token and phone number id are added.
        if (!whatsappEnabled || !hasText(ticket.getCustomerPhone())
                || !hasText(whatsappPhoneNumberId) || !hasText(whatsappAccessToken)) {
            return false;
        }
        try {
            restClient.post()
                    .uri(whatsappApiUrl + "/" + whatsappPhoneNumberId + "/messages")
                    .header("Authorization", "Bearer " + whatsappAccessToken)
                    .body(Map.of(
                            "messaging_product", "whatsapp",
                            "to", normalizePhone(ticket.getCustomerPhone()),
                            "type", "text",
                            "text", Map.of("body", body)))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private boolean sendSms(ServiceTicket ticket, String body) {
        // Generic SMS API integration.
        // Configure app.sms.api-url and app.sms.api-key for your SMS provider.
        // Request body sent: { "to": "...", "message": "...", "sender": "..." }
        if (!smsEnabled || !hasText(ticket.getCustomerPhone()) || !hasText(smsApiUrl) || !hasText(smsApiKey)) {
            return false;
        }
        try {
            restClient.post()
                    .uri(smsApiUrl)
                    .header("X-API-Key", smsApiKey)
                    .body(Map.of(
                            "to", normalizePhone(ticket.getCustomerPhone()),
                            "message", body,
                            "sender", smsSenderId))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String messageFor(ServiceTicket ticket, String action) {
        return "Dear " + ticket.getCustomerName() + ",\n\n"
                + "Your electronics service ticket #" + safeTicketId(ticket) + " has been " + action + ".\n"
                + "Product: " + ticket.getProductName() + "\n"
                + "Service address: " + customerAddress(ticket) + "\n"
                + "Service type: " + serviceCategoryLabel(ticket) + "\n"
                + "Issue: " + ticket.getIssueType() + "\n"
                + "Status: " + ticket.getStatus() + "\n"
                + "Expected visit: " + (ticket.getExpectedVisitDate() == null ? "To be confirmed" : ticket.getExpectedVisitDate()) + "\n\n"
                + "Thank you,\nElectronics Service Desk";
    }

    private String internalMessageFor(ServiceTicket ticket, String action) {
        return "Service ticket #" + safeTicketId(ticket) + " " + action + ".\n\n"
                + "Customer: " + ticket.getCustomerName() + "\n"
                + "Phone: " + ticket.getCustomerPhone() + "\n"
                + "Email: " + (hasText(ticket.getCustomerEmail()) ? ticket.getCustomerEmail() : "Not provided") + "\n"
                + "Service address: " + customerAddress(ticket) + "\n"
                + "Product: " + ticket.getProductName() + "\n"
                + "Serial: " + (hasText(ticket.getProductSerialNumber()) ? ticket.getProductSerialNumber() : "Not provided") + "\n"
                + "Service type: " + serviceCategoryLabel(ticket) + "\n"
                + warrantyDetailsFor(ticket)
                + maintenanceDetailsFor(ticket)
                + "Issue: " + ticket.getIssueType() + "\n"
                + "Priority: " + ticket.getPriority() + "\n"
                + "Status: " + ticket.getStatus() + "\n"
                + "Technician: " + technicianName(ticket) + "\n"
                + closedByLine(ticket)
                + "Expected visit: " + (ticket.getExpectedVisitDate() == null ? "To be confirmed" : ticket.getExpectedVisitDate()) + "\n\n"
                + "Complaint:\n" + ticket.getComplaintDetails();
    }

    private String employeeStatusMessageFor(ServiceTicket ticket, String action) {
        return "Service ticket #" + safeTicketId(ticket) + " has been " + action + ".\n\n"
                + "Customer: " + ticket.getCustomerName() + "\n"
                + "Phone: " + ticket.getCustomerPhone() + "\n"
                + "Service address: " + customerAddress(ticket) + "\n"
                + "Product: " + ticket.getProductName() + "\n"
                + "Service type: " + serviceCategoryLabel(ticket) + "\n"
                + "Issue: " + ticket.getIssueType() + "\n"
                + "Status: " + ticket.getStatus() + "\n"
                + "Technician: " + technicianName(ticket) + "\n\n"
                + closedByLine(ticket)
                + "OTP is shared only with the customer.";
    }

    private String warrantyCompanyMessageFor(ServiceTicket ticket) {
        return "Warranty service request #" + safeTicketId(ticket) + " requires company action.\n\n"
                + "Warranty company: " + (hasText(ticket.getWarrantyCompanyName()) ? ticket.getWarrantyCompanyName() : "Not provided") + "\n"
                + "Claim number: " + (hasText(ticket.getWarrantyClaimNumber()) ? ticket.getWarrantyClaimNumber() : "To be created") + "\n"
                + "Warranty valid until: " + (ticket.getWarrantyValidUntil() == null ? "Not provided" : ticket.getWarrantyValidUntil()) + "\n"
                + "Customer: " + ticket.getCustomerName() + "\n"
                + "Phone: " + ticket.getCustomerPhone() + "\n"
                + "Email: " + (hasText(ticket.getCustomerEmail()) ? ticket.getCustomerEmail() : "Not provided") + "\n"
                + "Service address: " + customerAddress(ticket) + "\n"
                + "Product: " + ticket.getProductName() + "\n"
                + "Serial: " + (hasText(ticket.getProductSerialNumber()) ? ticket.getProductSerialNumber() : "Not provided") + "\n"
                + "Issue: " + ticket.getIssueType() + "\n"
                + "Complaint:\n" + ticket.getComplaintDetails();
    }

    private String serviceCategoryLabel(ServiceTicket ticket) {
        if ("WARRANTY".equalsIgnoreCase(ticket.getServiceCategory())) {
            return "Warranty service";
        }
        if ("MAINTENANCE".equalsIgnoreCase(ticket.getServiceCategory())) {
            return "Maintenance service";
        }
        return "General service";
    }

    private String warrantyDetailsFor(ServiceTicket ticket) {
        if (!"WARRANTY".equalsIgnoreCase(ticket.getServiceCategory())) {
            return "";
        }
        return "Warranty company: " + (hasText(ticket.getWarrantyCompanyName()) ? ticket.getWarrantyCompanyName() : "Not provided") + "\n"
                + "Warranty company email: " + (hasText(ticket.getWarrantyCompanyEmail()) ? ticket.getWarrantyCompanyEmail() : "Not provided") + "\n"
                + "Claim number: " + (hasText(ticket.getWarrantyClaimNumber()) ? ticket.getWarrantyClaimNumber() : "To be created") + "\n"
                + "Warranty valid until: " + (ticket.getWarrantyValidUntil() == null ? "Not provided" : ticket.getWarrantyValidUntil()) + "\n";
    }

    private String maintenanceDetailsFor(ServiceTicket ticket) {
        if (!"MAINTENANCE".equalsIgnoreCase(ticket.getServiceCategory())) {
            return "";
        }
        return "Maintenance plan: " + (hasText(ticket.getMaintenancePlanName()) ? ticket.getMaintenancePlanName() : "Not provided") + "\n"
                + "Maintenance due date: " + (ticket.getMaintenanceDueDate() == null ? "Not provided" : ticket.getMaintenanceDueDate()) + "\n";
    }

    private String technicianName(ServiceTicket ticket) {
        return ticket.getAssignedTechnician() == null ? "a technician" : ticket.getAssignedTechnician().getFullName();
    }

    private String closedByLine(ServiceTicket ticket) {
        if (ticket.getClosedByUsername() == null || ticket.getClosedByUsername().isBlank()) {
            return "";
        }
        return "Resolved by: " + ticket.getClosedByUsername() + " (" + ticket.getClosedByRole() + ")\n";
    }

    private String customerAddress(ServiceTicket ticket) {
        return hasText(ticket.getCustomerAddress()) ? ticket.getCustomerAddress() : "Not provided";
    }

    private String safeTicketId(ServiceTicket ticket) {
        if (hasText(ticket.getServiceNumber())) {
            return ticket.getServiceNumber();
        }
        return ticket.getId() == null ? "NEW" : ticket.getId().toString();
    }

    private String raisedByEmail(ServiceTicket ticket) {
        return ticket.getRaisedBy() == null ? null : ticket.getRaisedBy().getEmail();
    }

    private String technicianEmail(ServiceTicket ticket) {
        return ticket.getAssignedTechnician() == null ? null : ticket.getAssignedTechnician().getEmail();
    }

    private String normalizePhone(String phone) {
        return phone.replaceAll("[^0-9]", "");
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
