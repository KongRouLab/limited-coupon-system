package lab.coupon.auth;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(schema = "coupon", name = "account")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    protected Account() {}

    Account(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    UUID id() { return id; }
    String passwordHash() { return passwordHash; }
}
