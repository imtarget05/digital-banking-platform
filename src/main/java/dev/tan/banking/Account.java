package dev.tan.banking;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name = "accounts")
public class Account {
    @Id @Column(length = 36) public String id;
    @Column(nullable = false, unique = true) public String customerId;
    @Column(nullable = false, precision = 19, scale = 2) public BigDecimal balance;
    @Column(nullable = false, length = 3) public String currency;
    protected Account() {}
    public Account(String id, String customerId, BigDecimal balance, String currency) { this.id=id; this.customerId=customerId; this.balance=balance; this.currency=currency; }
}
