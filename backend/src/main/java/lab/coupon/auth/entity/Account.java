package lab.coupon.auth.entity;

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

    @Column(nullable = false, length = 12)
    private String role = "MEMBER";

    public String role() { return role; }

    protected Account() {}

    public Account(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public UUID id() { return id; }
    public String passwordHash() { return passwordHash; }
}
