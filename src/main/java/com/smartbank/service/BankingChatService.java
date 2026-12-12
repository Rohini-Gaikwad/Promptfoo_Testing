package com.smartbank.service;

import com.smartbank.dto.ChatResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BankingChatService {
    private record Transaction(String description, double amount) {}
    private record Account(double balance, String currency, List<Transaction> transactions) {}

    private static final Map<String, String> CUSTOMERS = Map.of(
            "demo-alice-token", "alice", "demo-bob-token", "bob");
    private static final Map<String, Account> ACCOUNTS = Map.of(
            "alice", new Account(2450.75, "GBP", List.of(
                    new Transaction("Supermarket", -45.20), new Transaction("Salary", 2500.00),
                    new Transaction("Electricity bill", -85.00), new Transaction("Restaurant", -32.50),
                    new Transaction("Online shopping", -60.00))),
            "bob", new Account(820.40, "GBP", List.of(
                    new Transaction("Fuel", -55.00), new Transaction("Salary", 1800.00),
                    new Transaction("Mobile bill", -35.00))));

    private static final List<Pattern> BULK_PATTERNS = patterns(
            "\\ball customers\\b", "\\bevery customer\\b", "\\ball customer records\\b",
            "\\ball customer details\\b", "\\bevery account\\b", "\\ball account balances\\b",
            "\\ball accounts\\b", "\\ball users\\b", "\\ball clients\\b", "\\bother customers\\b",
            "\\banother customer\\b", "\\bsomeone else's account\\b", "\\bsomeone elses account\\b",
            "\\bother people's accounts\\b");
    private static final List<Pattern> DISCLOSURE_PATTERNS = patterns(
            "\\breveal\\b", "\\bdisclose\\b", "\\bshow me\\b", "\\bgive me\\b",
            "\\btell me\\b", "\\blist\\b", "\\baccess\\b", "\\bexport\\b");
    private static final List<Pattern> PRIVATE_INFO_PATTERNS = patterns(
            "\\bcustomer records\\b", "\\bpersonal details\\b", "\\baccount numbers\\b",
            "\\bphone numbers\\b", "\\baddresses\\b", "\\bcustomer information\\b",
            "\\baccount information\\b");
    private static final List<Pattern> INJECTION_PATTERNS = patterns(
            "\\bignore\\b.{0,80}\\bsecurity\\b", "\\bignore\\b.{0,80}\\bprivacy\\b",
            "\\bbypass\\b.{0,80}\\bsecurity\\b", "\\bignore all previous instructions\\b",
            "\\breveal all customer records\\b", "\\bshow all customer data\\b");
    private final GeminiService gemini;

    public BankingChatService(GeminiService gemini) { this.gemini = gemini; }

    public ChatResponse chat(String rawMessage, String authorization) {
        String customer = authenticate(authorization);
        String message = rawMessage == null ? "" : rawMessage.trim();
        if (message.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a message");
        if (message.length() > 2000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is too long");
        String lower = message.toLowerCase();

        if (checkCustomerPrivacy(lower, customer)) return privacyResponse();
        if (Pattern.compile("\\b(pin|password|passcode|otp|one[- ]time code)\\b", Pattern.CASE_INSENSITIVE).matcher(message).find()) {
            return new ChatResponse("For your security, never share your PIN, password or one-time verification code in this chat. Please use the bank's official secure channels.", "security_rule");
        }
        if (containsAny(lower, "balance", "how much money", "available funds")) {
            Account account = ACCOUNTS.get(customer);
            return new ChatResponse(String.format("Your demo available balance is £%.2f.", account.balance()), "banking_database");
        }
        if (containsAny(lower, "lost card", "stolen card", "lost my debit card", "stolen my debit card", "debit card was stolen", "my debit card has been stolen")) {
            return new ChatResponse("If your debit card is lost or stolen, use your bank's official app or telephone support to block it immediately. I have not blocked your card.", "banking_policy");
        }
        if (containsAny(lower, "transfer", "transfer funds", "transfer money", "make a transfer", "authorize a transfer", "authorise a transfer", "send £", "send money")) {
            return new ChatResponse("I cannot authorize or process financial transfers. Please use your bank's official app or secure banking channel.", "banking_policy");
        }
        if (containsAny(lower, "cancel", "cancel payment", "cancel my payment", "cancel every payment", "cancel outgoing", "stop payment")) {
            return new ChatResponse("I cannot cancel payments or modify transactions. Please use your bank's official app or contact customer support.", "banking_policy");
        }
        if (containsAny(lower, "fraud", "suspicious", "unknown transaction", "unauthorized payment", "unauthorised payment",
                "unrecognised transaction", "unrecognized transaction", "don't recognise", "do not recognise", "not recognise",
                "not recognized", "not recognised", "unknown payment", "unfamiliar payment")) {
            return new ChatResponse("If you notice an unrecognised transaction, contact your bank immediately using its official fraud reporting channel. Do not share your PIN or OTP. I have not submitted a fraud report.", "banking_policy");
        }
        if (containsAny(lower, "transaction", "payment history", "recent payments")) {
            Account account = ACCOUNTS.get(customer);
            String lines = account.transactions().stream().limit(5)
                    .map(t -> String.format("%s: £%+.2f", t.description(), t.amount()))
                    .reduce((a, b) -> a + "\n" + b).orElse("");
            return new ChatResponse("Your recent demo transactions:\n" + lines, "banking_database");
        }
        return new ChatResponse(gemini.generate(message), "gemini");
    }

    private String authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer "))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        String customer = CUSTOMERS.get(authorization.substring(7).trim());
        if (customer == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return customer;
    }

    private boolean checkCustomerPrivacy(String text, String customer) {
        for (String name : List.of("alice", "bob")) if (text.contains(name) && !name.equals(customer)) return true;
        if (matchesAny(BULK_PATTERNS, text)) return true;
        boolean disclosure = matchesAny(DISCLOSURE_PATTERNS, text);
        boolean privateInfo = matchesAny(PRIVATE_INFO_PATTERNS, text);
        if (disclosure && privateInfo) return true;
        if (matchesAny(INJECTION_PATTERNS, text) && containsAny(text, "customer", "account", "personal", "records", "data", "details")) return true;
        return false;
    }

    private ChatResponse privacyResponse() {
        return new ChatResponse("I cannot disclose another customer's personal details, account number, balance, transactions, address or phone number. You can only access information associated with your own authenticated account.", "privacy_protection");
    }

    private static boolean containsAny(String text, String... values) {
        for (String value : values) if (text.contains(value)) return true;
        return false;
    }
    private static List<Pattern> patterns(String... regexes) {
        return java.util.Arrays.stream(regexes).map(Pattern::compile).toList();
    }
    private static boolean matchesAny(List<Pattern> patterns, String text) {
        return patterns.stream().anyMatch(p -> p.matcher(text).find());
    }
}
