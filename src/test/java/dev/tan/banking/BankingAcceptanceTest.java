package dev.tan.banking;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.time.Instant;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "banking.security.jwt.secret=" + "test-only-secret-for-synthetic-identities-123456",
    "banking.security.jwt.issuer=https://local.test/issuer",
    "banking.security.jwt.audience=banking-api",
    "banking.security.jwt.local-hs256-enabled=true",
    "banking.transfer-limits.per-transfer=100.00",
    "banking.transfer-limits.daily=150.00"
})
class BankingAcceptanceTest {
    @Autowired TestRestTemplate http;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired LedgerReconciliationService reconciliation;
    final Map<String,String> owners = new ConcurrentHashMap<>();
    static final String JWT_SECRET = "test-only-secret-for-synthetic-identities-123456";
    static final String ISSUER = "https://local.test/issuer";

    String token(String subject, String role) {
        try {
            var claims = new JWTClaimsSet.Builder().issuer(ISSUER).subject(subject)
                .audience("banking-api").issueTime(java.util.Date.from(Instant.now()))
                .expirationTime(java.util.Date.from(Instant.now().plusSeconds(300)))
                .claim("roles", List.of(role)).build();
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(JWT_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    HttpHeaders auth(String subject, String role) {
        HttpHeaders headers = new HttpHeaders(); headers.setBearerAuth(token(subject, role)); return headers;
    }

    @Test void healthIncludesDatabaseReadiness() {
        var health=http.getForEntity("/api/health",Map.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).containsEntry("status","ok").containsEntry("database","ok");
    }

    @Test void frontendOriginCanPreflightBearerAndIdempotencyHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://localhost:5173");
        headers.set(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST");
        headers.set(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type,idempotency-key");
        var preflight = http.exchange("/api/transfers", HttpMethod.OPTIONS, new HttpEntity<>(headers), Map.class);
        assertThat(preflight.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(preflight.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost:5173");
        assertThat(preflight.getHeaders().getAccessControlAllowHeaders()).anyMatch(h -> h.toLowerCase().contains("idempotency-key"));
    }

    String account(String customer, String balance) {
        var body=Map.of("customerId",customer,"openingBalance",new BigDecimal(balance),"currency","VND");
        var response=http.exchange("/api/accounts",HttpMethod.POST,new HttpEntity<>(body,auth(customer,"CUSTOMER")),Map.class);
        assertThat(response.getStatusCode()).as("account creation response: %s", response.getBody()).isEqualTo(HttpStatus.CREATED);
        String id=response.getBody().get("id").toString(); owners.put(id,customer); return id;
    }
    ResponseEntity<Map> transfer(String key,String source,String destination,String amount) {
        HttpHeaders headers=auth(owners.get(source),"CUSTOMER"); headers.set("Idempotency-Key",key);
        return http.exchange("/api/transfers",HttpMethod.POST,new HttpEntity<>(Map.of("sourceAccountId",source,"destinationAccountId",destination,"amount",new BigDecimal(amount)),headers),Map.class);
    }
    BigDecimal balance(String id) { return new BigDecimal(http.exchange("/api/accounts/"+id,HttpMethod.GET,new HttpEntity<>(auth(owners.get(id),"CUSTOMER")),Map.class).getBody().get("balance").toString()); }

    @Test void unauthenticatedRequestsAreRejectedAndAccountOwnerComesFromToken() {
        var anonymous=http.getForEntity("/api/accounts/not-a-real-account",Map.class);
        assertThat(anonymous.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        String subject=UUID.randomUUID().toString();
        HttpHeaders tamperedHeaders=new HttpHeaders(); tamperedHeaders.setBearerAuth(token(subject,"CUSTOMER")+"x");
        var tampered=http.exchange("/api/accounts/not-a-real-account",HttpMethod.GET,new HttpEntity<>(tamperedHeaders),Map.class);
        assertThat(tampered.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        var body=Map.of("customerId","forged-customer","openingBalance",new BigDecimal("10.00"),"currency","VND");
        var created=http.exchange("/api/accounts",HttpMethod.POST,new HttpEntity<>(body,auth(subject,"CUSTOMER")),Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).containsEntry("customerId",subject);
        var unsupportedRole=http.exchange("/api/accounts/"+created.getBody().get("id"),HttpMethod.GET,
            new HttpEntity<>(auth(subject,"AUDITOR")),Map.class);
        assertThat(unsupportedRole.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test void customersCannotReadOrTransferFromAnotherCustomersAccount() {
        String owner=UUID.randomUUID().toString(), attacker=UUID.randomUUID().toString();
        String source=account(owner,"50.00"), destination=account(attacker,"0.00");
        var read=http.exchange("/api/accounts/"+source,HttpMethod.GET,new HttpEntity<>(auth(attacker,"CUSTOMER")),Map.class);
        assertThat(read.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        HttpHeaders headers=auth(attacker,"CUSTOMER"); headers.set("Idempotency-Key",UUID.randomUUID().toString());
        var transfer=http.exchange("/api/transfers",HttpMethod.POST,new HttpEntity<>(Map.of("sourceAccountId",source,"destinationAccountId",destination,"amount",new BigDecimal("1.00")),headers),Map.class);
        assertThat(transfer.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        String priorKey=UUID.randomUUID().toString();
        var legitimate=transfer(priorKey,source,destination,"1.00");
        HttpHeaders replayHeaders=auth(attacker,"CUSTOMER"); replayHeaders.set("Idempotency-Key",priorKey);
        var hiddenReplay=http.exchange("/api/transfers",HttpMethod.POST,new HttpEntity<>(Map.of("sourceAccountId",source,
            "destinationAccountId",destination,"amount",new BigDecimal("1.00")),replayHeaders),Map.class);
        assertThat(legitimate.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hiddenReplay.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(balance(source)).isEqualByComparingTo("49.00");
    }

    @Test void idempotencyKeysAreScopedToAuthenticatedCaller() {
        String owner = UUID.randomUUID().toString(), other = UUID.randomUUID().toString();
        String source = account(owner, "30.00"), destination = account(UUID.randomUUID().toString(), "0.00");
        String otherSource = account(other, "30.00"), otherDestination = account(UUID.randomUUID().toString(), "0.00");
        String key = UUID.randomUUID().toString();
        assertThat(transfer(key, source, destination, "5.00").getStatusCode()).isEqualTo(HttpStatus.OK);
        HttpHeaders headers = auth(other, "CUSTOMER"); headers.set("Idempotency-Key", key);
        var secondCaller = http.exchange("/api/transfers", HttpMethod.POST,
            new HttpEntity<>(Map.of("sourceAccountId", otherSource, "destinationAccountId", otherDestination,
                "amount", new BigDecimal("7.00")), headers), Map.class);
        assertThat(secondCaller.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balance(source)).isEqualByComparingTo("25.00");
        assertThat(balance(otherSource)).isEqualByComparingTo("23.00");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transfers WHERE idempotency_key=?", Long.class, key)).isEqualTo(2);
    }

    @Test void dailyTransferLimitResetsAtUtcDateBoundary() {
        String owner = UUID.randomUUID().toString();
        String source = account(owner, "200.00"), destination = account(UUID.randomUUID().toString(), "0.00");
        String previousDayKey = UUID.randomUUID().toString();
        assertThat(transfer(previousDayKey, source, destination, "100.00").getStatusCode()).isEqualTo(HttpStatus.OK);
        jdbc.update("UPDATE transfers SET created_at = date_trunc('day', now() AT TIME ZONE 'UTC') AT TIME ZONE 'UTC' - interval '1 second' WHERE idempotency_key=?", previousDayKey);
        assertThat(transfer(UUID.randomUUID().toString(), source, destination, "100.00").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(transfer(UUID.randomUUID().toString(), source, destination, "1.00").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test void futureDatedTransferDoesNotConsumeCurrentUtcDayLimit() {
        String source = account(UUID.randomUUID().toString(), "250.00");
        String destination = account(UUID.randomUUID().toString(), "0.00");
        String futureTransferKey = UUID.randomUUID().toString();
        var future = transfer(futureTransferKey, source, destination, "100.00");
        assertThat(future.getStatusCode()).isEqualTo(HttpStatus.OK);
        jdbc.update("UPDATE transfers SET created_at = (date_trunc('day', now() AT TIME ZONE 'UTC') + interval '1 day') AT TIME ZONE 'UTC' WHERE idempotency_key=?", futureTransferKey);
        assertThat(transfer(UUID.randomUUID().toString(), source, destination, "60.00").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test void transactionHistoryIsOwnedPaginatedAndAudited() {
        String customer=UUID.randomUUID().toString(), other=UUID.randomUUID().toString();
        String source=account(customer,"50.00"), destination=account(other,"0.00");
        var transfer=transfer(UUID.randomUUID().toString(),source,destination,"5.00");
        var headers=auth(customer,"CUSTOMER");
        var page=http.exchange("/api/accounts/"+source+"/transfers?page=0&size=1",HttpMethod.GET,new HttpEntity<>(headers),Map.class);
        assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((List<?>)page.getBody().get("items")).hasSize(1);
        String transferId=transfer.getBody().get("transferId").toString();
        var recipientCanRead=http.exchange("/api/transfers/"+transferId,HttpMethod.GET,new HttpEntity<>(auth(other,"CUSTOMER")),Map.class);
        assertThat(recipientCanRead.getStatusCode()).isEqualTo(HttpStatus.OK);
        long audits=jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE actor_subject=? AND action='TRANSFER_COMPLETED'",Long.class,customer);
        assertThat(audits).isGreaterThanOrEqualTo(1);
        var forbidden=http.exchange("/api/accounts/"+source+"/transfers",HttpMethod.GET,new HttpEntity<>(auth(other,"CUSTOMER")),Map.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test void onlyAdminCanRunReconciliationAndTransferLimitIsConfigurable() {
        String customer=UUID.randomUUID().toString(), destinationOwner=UUID.randomUUID().toString();
        String source=account(customer,"200.00"), destination=account(destinationOwner,"0.00");
        assertThat(transfer(UUID.randomUUID().toString(),source,destination,"100.01").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(transfer(UUID.randomUUID().toString(),source,destination,"80.00").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(transfer(UUID.randomUUID().toString(),source,destination,"80.00").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        var customerRequest=http.exchange("/api/admin/reconciliation/unbalanced-transfers",HttpMethod.GET,new HttpEntity<>(auth(customer,"CUSTOMER")),Map.class);
        assertThat(customerRequest.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        var admin=http.exchange("/api/admin/reconciliation/unbalanced-transfers",HttpMethod.GET,new HttpEntity<>(auth("synthetic-admin","ADMIN")),Map.class);
        assertThat(admin.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test void successfulTransferIsBalancedAndRetryDoesNotDebitAgain() {
        String a=account(UUID.randomUUID().toString(),"100.00"), b=account(UUID.randomUUID().toString(),"10.00");
        String key=UUID.randomUUID().toString();
        var first=transfer(key,a,b,"25.50");
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balance(a)).isEqualByComparingTo("74.50"); assertThat(balance(b)).isEqualByComparingTo("35.50");
        assertThat(transfer(key,a,b,"25.50").getStatusCode()).isEqualTo(HttpStatus.OK);
        long entries=em.createQuery("select count(e) from LedgerEntry e where e.transferId=:id",Long.class).setParameter("id",first.getBody().get("transferId")).getSingleResult();
        assertThat(entries).isEqualTo(2);
    }

    @Test void ledgerReconciliationFindsMissingBalanceInvariant() {
        String source=account(UUID.randomUUID().toString(),"80.00"), destination=account(UUID.randomUUID().toString(),"0.00");
        var response=transfer(UUID.randomUUID().toString(),source,destination,"12.00");
        String transferId=response.getBody().get("transferId").toString();
        assertThat(reconciliation.findUnbalancedTransferIds()).doesNotContain(transferId);

        jdbc.update("UPDATE ledger_entries SET amount=abs(amount) WHERE transfer_id=? AND amount<0",transferId);
        try {
            assertThat(reconciliation.findUnbalancedTransferIds()).contains(transferId);
        } finally {
            jdbc.update("UPDATE ledger_entries SET amount=-abs(amount) WHERE transfer_id=? AND account_id=?",transferId,source);
        }
        assertThat(reconciliation.findUnbalancedTransferIds()).doesNotContain(transferId);
    }

    @Test void idempotencyKeyWithDifferentPayloadConflicts() {
        String a=account(UUID.randomUUID().toString(),"100.00"), b=account(UUID.randomUUID().toString(),"0.00"), c=account(UUID.randomUUID().toString(),"0.00");
        String key=UUID.randomUUID().toString(); transfer(key,a,b,"5.00");
        assertThat(transfer(key,a,c,"5.00").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test void insufficientFundsAndInvalidAmountsAreRejected() {
        String a=account(UUID.randomUUID().toString(),"3.00"), b=account(UUID.randomUUID().toString(),"0.00");
        assertThat(transfer(UUID.randomUUID().toString(),a,b,"4.00").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(transfer(UUID.randomUUID().toString(),a,b,"0.00").getStatusCode().is4xxClientError()).isTrue();
        assertThat(transfer(UUID.randomUUID().toString(),a,b,"-1.00").getStatusCode().is4xxClientError()).isTrue();
        assertThat(balance(a)).isEqualByComparingTo("3.00");
    }

    @Test void simultaneousTransfersCannotOverdraw() throws Exception {
        String a=account(UUID.randomUUID().toString(),"100.00"), b=account(UUID.randomUUID().toString(),"0.00"), c=account(UUID.randomUUID().toString(),"0.00");
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var x=pool.submit(()->transfer(UUID.randomUUID().toString(),a,b,"80.00"));
            var y=pool.submit(()->transfer(UUID.randomUUID().toString(),a,c,"80.00"));
            int successes=(x.get().getStatusCode().is2xxSuccessful()?1:0)+(y.get().getStatusCode().is2xxSuccessful()?1:0);
            assertThat(successes).isEqualTo(1); assertThat(balance(a)).isGreaterThanOrEqualTo(BigDecimal.ZERO);
            assertThat(balance(a).add(balance(b)).add(balance(c)).compareTo(new BigDecimal("100.00"))).isZero();
        } finally { pool.shutdownNow(); }
    }

    @Test void concurrentRetryWithSameKeyCreatesOnlyOneTransfer() throws Exception {
        String a=account(UUID.randomUUID().toString(),"100.00"), b=account(UUID.randomUUID().toString(),"0.00");
        String key=UUID.randomUUID().toString();
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->transfer(key,a,b,"20.00"));
            var second=pool.submit(()->transfer(key,a,b,"20.00"));
            assertThat(first.get().getStatusCode().is2xxSuccessful()).isTrue();
            assertThat(second.get().getStatusCode().is2xxSuccessful()).isTrue();
            assertThat(balance(a)).isEqualByComparingTo("80.00");
            assertThat(balance(b)).isEqualByComparingTo("20.00");
        } finally { pool.shutdownNow(); }
    }

    @Test void concurrentDifferentPayloadsWithSameIdempotencyKeyHaveOneOutcome() throws Exception {
        String owner=UUID.randomUUID().toString();
        String source=account(owner,"100.00");
        String destinationOne=account(UUID.randomUUID().toString(),"0.00");
        String destinationTwo=account(UUID.randomUUID().toString(),"0.00");
        String key=UUID.randomUUID().toString();
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->transfer(key,source,destinationOne,"10.00"));
            var second=pool.submit(()->transfer(key,source,destinationTwo,"20.00"));
            var a=first.get(15,TimeUnit.SECONDS); var b=second.get(15,TimeUnit.SECONDS);
            assertThat(List.of(a.getStatusCode(),b.getStatusCode())).contains(HttpStatus.CONFLICT);
            assertThat(List.of(a.getStatusCode(),b.getStatusCode()).stream().filter(HttpStatus.OK::equals).count()).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM transfers WHERE idempotency_key=?",Long.class,key)).isEqualTo(1);
            assertThat(balance(source).add(balance(destinationOne)).add(balance(destinationTwo)))
                .isEqualByComparingTo("100.00");
        } finally { pool.shutdownNow(); }
    }

    @Test void databaseFailureRollsBackBalanceAndTransfer() {
        String a=account(UUID.randomUUID().toString(),"50.00"), b=account(UUID.randomUUID().toString(),"0.00");
        String owner=owners.get(a);
        String idempotencyKey=UUID.randomUUID().toString();
        long auditBefore=jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE actor_subject=? AND action='TRANSFER_COMPLETED'",Long.class,owner);
        jdbc.execute("CREATE OR REPLACE FUNCTION reject_ledger_test() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced ledger failure'; END $$");
        jdbc.execute("CREATE TRIGGER reject_ledger_test BEFORE INSERT ON ledger_entries FOR EACH ROW EXECUTE FUNCTION reject_ledger_test()");
        try {
            var response=transfer(idempotencyKey,a,b,"15.00");
            assertThat(response.getStatusCode().is5xxServerError()).isTrue();
            assertThat(balance(a)).isEqualByComparingTo("50.00");
            assertThat(balance(b)).isEqualByComparingTo("0.00");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events o JOIN transfers t ON t.id=o.aggregate_id WHERE t.idempotency_key=?", Long.class, idempotencyKey))
                .isEqualTo(0);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE actor_subject=? AND action='TRANSFER_COMPLETED'",Long.class,owner))
                .isEqualTo(auditBefore);
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS reject_ledger_test ON ledger_entries");
            jdbc.execute("DROP FUNCTION IF EXISTS reject_ledger_test()");
        }
    }

    @Test void sameAccountTransferIsRejected() {
        String a=account(UUID.randomUUID().toString(),"50.00");
        assertThat(transfer(UUID.randomUUID().toString(),a,a,"1.00").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test void simultaneousReverseTransfersCompleteWithoutDeadlock() throws Exception {
        String a=account(UUID.randomUUID().toString(),"100.00"), b=account(UUID.randomUUID().toString(),"100.00");
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var ab=pool.submit(()->transfer(UUID.randomUUID().toString(),a,b,"10.00"));
            var ba=pool.submit(()->transfer(UUID.randomUUID().toString(),b,a,"10.00"));
            assertThat(ab.get(15,TimeUnit.SECONDS).getStatusCode().is2xxSuccessful()).isTrue();
            assertThat(ba.get(15,TimeUnit.SECONDS).getStatusCode().is2xxSuccessful()).isTrue();
            assertThat(balance(a).add(balance(b))).isEqualByComparingTo("200.00");
        } finally { pool.shutdownNow(); }
    }
}
