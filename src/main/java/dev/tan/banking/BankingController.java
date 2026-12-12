package dev.tan.banking;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@RestController
@RequestMapping("/api")
public class BankingController {
    private static final BigDecimal MAX_MONEY = new BigDecimal("99999999999999999.99");
    private final EntityManager em;
    private final AuditLogService audit;
    private final LedgerReconciliationService reconciliation;
    private final OutboxEventService outboxEvents;
    private final BigDecimal perTransferLimit;
    private final BigDecimal dailyTransferLimit;

    public BankingController(EntityManager em, AuditLogService audit, LedgerReconciliationService reconciliation,
        OutboxEventService outboxEvents,
        @Value("${banking.transfer-limits.per-transfer:99999999999999999.99}") BigDecimal perTransferLimit,
        @Value("${banking.transfer-limits.daily:99999999999999999.99}") BigDecimal dailyTransferLimit) {
        if (perTransferLimit.signum() <= 0 || dailyTransferLimit.signum() <= 0)
            throw new IllegalArgumentException("Configured transfer limits must be positive");
        this.em = em; this.audit = audit; this.reconciliation = reconciliation; this.outboxEvents = outboxEvents;
        this.perTransferLimit = perTransferLimit; this.dailyTransferLimit = dailyTransferLimit;
    }

    @GetMapping("/health")
    public Map<String,String> health() {
        em.createNativeQuery("SELECT 1").getSingleResult();
        return Map.of("status", "ok", "database", "ok");
    }

    public record AccountRequest(String customerId, BigDecimal openingBalance, String currency) {}
    public record TransferRequest(String sourceAccountId, String destinationAccountId, BigDecimal amount) {}

    @PostMapping("/accounts") @ResponseStatus(HttpStatus.CREATED) @Transactional
    public Map<String,Object> createAccount(@RequestBody AccountRequest request, Authentication authentication) {
        if (request == null || request.openingBalance() == null || request.openingBalance().signum() < 0
            || !fitsMoney(request.openingBalance()) || request.currency() == null || !request.currency().matches("[A-Za-z]{3}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid account fields");
        String owner = authentication.getName();
        String id = UUID.randomUUID().toString();
        String currency = request.currency().toUpperCase(Locale.ROOT);
        em.persist(new Account(id, owner, request.openingBalance(), currency));
        audit.record(owner, "ACCOUNT_CREATED", "ACCOUNT", id, "currency=" + currency);
        return Map.of("id", id, "customerId", owner, "balance", request.openingBalance(), "currency", currency);
    }

    @GetMapping("/accounts/{id}") @Transactional
    public Map<String,Object> account(@PathVariable String id, Authentication authentication) {
        Account account = findAccount(id);
        requireOwnerOrAdmin(account, authentication);
        audit.record(authentication.getName(), "ACCOUNT_READ", "ACCOUNT", id, null);
        return Map.of("id", account.id, "customerId", account.customerId, "balance", account.balance, "currency", account.currency);
    }

    @PostMapping("/transfers") @Transactional
    public Map<String,Object> transfer(@RequestHeader("Idempotency-Key") String key, @RequestBody TransferRequest request,
                                       Authentication authentication) {
        if (key.isBlank() || key.length() > 120) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid idempotency key");
        if (request == null || request.sourceAccountId() == null || request.destinationAccountId() == null || request.amount() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing transfer fields");
        if (!fitsMoney(request.amount()) || request.amount().signum() <= 0
            || request.sourceAccountId().equals(request.destinationAccountId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid transfer");

        Account ownedSource = findAccount(request.sourceAccountId());
        if (!ownedSource.customerId.equals(authentication.getName()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");

        // Serialize reuse of a key even when competing requests target disjoint accounts.
        String caller = authentication.getName();
        String scopedKey = caller.length() + ":" + caller + key;
        em.createNativeQuery("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
            .setParameter("key", scopedKey).getSingleResult();
        Transfer previous = findByIdempotencyKey(caller, key);
        if (previous != null) {
            ensureSamePayload(previous, request);
            audit.record(authentication.getName(), "TRANSFER_REPLAYED", "TRANSFER", previous.id, null);
            return response(previous);
        }

        if (request.amount().compareTo(perTransferLimit) > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Configured per-transfer limit exceeded");
        List<String> ids = new ArrayList<>(List.of(request.sourceAccountId(), request.destinationAccountId()));
        Collections.sort(ids);
        Map<String,Account> locked = new HashMap<>();
        try {
            for (String id : ids) {
                Account account = em.find(Account.class, id, LockModeType.PESSIMISTIC_WRITE);
                if (account == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
                // The source was read before locking for ownership validation; refresh it after acquiring
                // the lock so a waiter never writes a stale balance from its earlier managed snapshot.
                em.refresh(account, LockModeType.PESSIMISTIC_WRITE);
                locked.put(id, account);
            }
        } catch (jakarta.persistence.LockTimeoutException | jakarta.persistence.PessimisticLockException lockFailure) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Concurrent transfer conflict, retry with the same idempotency key", lockFailure);
        }
        previous = findByIdempotencyKey(caller, key);
        if (previous != null) {
            ensureSamePayload(previous, request);
            audit.record(authentication.getName(), "TRANSFER_REPLAYED", "TRANSFER", previous.id, null);
            return response(previous);
        }
        Account source = locked.get(request.sourceAccountId()), destination = locked.get(request.destinationAccountId());
        if (!source.currency.equals(destination.currency)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Currency mismatch");
        if (source.balance.compareTo(request.amount()) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient funds");
        var utcToday = LocalDate.now(ZoneOffset.UTC);
        var utcDayStart = utcToday.atStartOfDay().toInstant(ZoneOffset.UTC);
        var utcDayEnd = utcToday.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        BigDecimal alreadyTransferred = (BigDecimal) em.createNativeQuery(
            "SELECT COALESCE(SUM(amount), 0) FROM transfers WHERE source_account_id = :source AND created_at >= :start AND created_at < :end")
            .setParameter("source", source.id).setParameter("start", utcDayStart).setParameter("end", utcDayEnd).getSingleResult();
        if (alreadyTransferred.add(request.amount()).compareTo(dailyTransferLimit) > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Configured daily transfer limit exceeded");
        Transfer transfer = new Transfer(key, caller, source.id, destination.id, request.amount(), source.currency);
        source.balance = source.balance.subtract(request.amount());
        destination.balance = destination.balance.add(request.amount());
        em.persist(transfer);
        em.persist(new LedgerEntry(transfer.id, source.id, request.amount().negate()));
        em.persist(new LedgerEntry(transfer.id, destination.id, request.amount()));
        em.flush(); // ensure the transfer row exists before the outbox foreign key is inserted
        outboxEvents.recordTransferCompleted(transfer);
        audit.record(authentication.getName(), "TRANSFER_COMPLETED", "TRANSFER", transfer.id, "currency=" + transfer.currency);
        em.flush();
        return response(transfer);
    }

    @GetMapping("/accounts/{id}/transfers") @Transactional
    public Map<String,Object> history(@PathVariable String id, @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size, Authentication authentication) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
        Account account = findAccount(id);
        requireOwnerOrAdmin(account, authentication);
        long total = ((Number) em.createNativeQuery("SELECT count(*) FROM transfers WHERE source_account_id=:id OR destination_account_id=:id")
            .setParameter("id", id).getSingleResult()).longValue();
        @SuppressWarnings("unchecked") List<Object[]> rows = em.createNativeQuery("""
            SELECT id, source_account_id, destination_account_id, amount, currency, created_at
            FROM transfers WHERE source_account_id=:id OR destination_account_id=:id
            ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset
            """).setParameter("id", id).setParameter("limit", size).setParameter("offset", (long) page * size).getResultList();
        List<Map<String,Object>> items = rows.stream().map(row -> Map.<String,Object>of("transferId", row[0],
            "sourceAccountId", row[1], "destinationAccountId", row[2], "amount", row[3], "currency", row[4], "createdAt", row[5])).toList();
        audit.record(authentication.getName(), "TRANSACTION_HISTORY_READ", "ACCOUNT", id, "page=" + page + ",size=" + size);
        return Map.of("items", items, "page", page, "size", size, "total", total);
    }

    @GetMapping("/admin/reconciliation/unbalanced-transfers") @Transactional
    public Map<String,Object> unbalancedTransfers(Authentication authentication) {
        List<String> ids = reconciliation.findUnbalancedTransferIds();
        audit.record(authentication.getName(), "LEDGER_RECONCILIATION", "LEDGER", "all", "anomalies=" + ids.size());
        return Map.of("unbalancedTransferIds", ids, "count", ids.size());
    }

    @GetMapping("/transfers/{id}") @Transactional
    public Map<String,Object> transferById(@PathVariable String id, Authentication authentication) {
        Transfer transfer = em.find(Transfer.class, id);
        if (transfer == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transfer not found");
        Account source = findAccount(transfer.sourceAccountId), destination = findAccount(transfer.destinationAccountId);
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        boolean participant = source.customerId.equals(authentication.getName()) || destination.customerId.equals(authentication.getName());
        if (!admin && !participant) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transfer not found");
        audit.record(authentication.getName(), "TRANSFER_READ", "TRANSFER", id, null);
        return response(transfer);
    }

    private Account findAccount(String id) {
        Account account = em.find(Account.class, id);
        if (account == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        return account;
    }

    private void requireOwnerOrAdmin(Account account, Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!admin && !account.customerId.equals(authentication.getName()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
    }

    private Transfer findByIdempotencyKey(String caller, String key) {
        return em.createQuery("select t from Transfer t where t.callerSubject=:caller and t.idempotencyKey=:key", Transfer.class)
            .setParameter("caller", caller).setParameter("key", key).getResultStream().findFirst().orElse(null);
    }

    private void ensureSamePayload(Transfer previous, TransferRequest request) {
        if (!previous.sourceAccountId.equals(request.sourceAccountId())
            || !previous.destinationAccountId.equals(request.destinationAccountId())
            || previous.amount.compareTo(request.amount()) != 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was already used with a different payload");
    }

    private Map<String,Object> response(Transfer transfer) {
        return Map.of("transferId", transfer.id, "sourceAccountId", transfer.sourceAccountId,
            "destinationAccountId", transfer.destinationAccountId, "amount", transfer.amount,
            "currency", transfer.currency, "status", "completed");
    }

    private boolean fitsMoney(BigDecimal amount) {
        return amount.scale() <= 2 && amount.compareTo(MAX_MONEY) <= 0;
    }
}
