package dev.tan.banking;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Table(name="transfers", uniqueConstraints=@UniqueConstraint(columnNames={"callerSubject", "idempotencyKey"}))
public class Transfer {
    @Id @Column(length=36) public String id;
    @Column(nullable=false, length=120) public String idempotencyKey;
    @Column(nullable=false, length=255) public String callerSubject;
    @Column(nullable=false, length=36) public String sourceAccountId;
    @Column(nullable=false, length=36) public String destinationAccountId;
    @Column(nullable=false, precision=19, scale=2) public BigDecimal amount;
    @Column(nullable=false, length=3) public String currency;
    @Column(nullable=false) public Instant createdAt;
    protected Transfer() {}
    public Transfer(String key, String callerSubject, String source, String destination, BigDecimal amount, String currency) { id=java.util.UUID.randomUUID().toString(); idempotencyKey=key; this.callerSubject=callerSubject; sourceAccountId=source; destinationAccountId=destination; this.amount=amount; this.currency=currency; createdAt=Instant.now(); }
}
