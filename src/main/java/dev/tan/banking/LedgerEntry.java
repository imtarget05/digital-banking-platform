package dev.tan.banking;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Table(name="ledger_entries")
public class LedgerEntry {
    @Id @Column(length=36) public String id;
    @Column(nullable=false, length=36) public String transferId;
    @Column(nullable=false, length=36) public String accountId;
    @Column(nullable=false, precision=19, scale=2) public BigDecimal amount;
    @Column(nullable=false) public Instant createdAt;
    protected LedgerEntry() {}
    public LedgerEntry(String transferId, String accountId, BigDecimal amount) { this.id=java.util.UUID.randomUUID().toString(); this.transferId=transferId; this.accountId=accountId; this.amount=amount; this.createdAt=Instant.now(); }
}
