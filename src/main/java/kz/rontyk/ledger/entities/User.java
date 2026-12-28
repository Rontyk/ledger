package kz.rontyk.ledger.entities;

import jakarta.persistence.*;
import kz.rontyk.ledger.exception.WalletAlreadyExistException;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Getter
@Table(name = "_user")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends AbstractEntity<Long> {

    private static final String PHONE_FORMAT = "^\\+7\\d{10}$";

    private User(UUID keycloakId, String name, String surname, String phone) {
        this.keycloakId = keycloakId;
        this.name = name;
        this.surname = surname;
        this.phone = phone;
    }

    public static User create(UUID keycloakId, String name, String surname, String phone) {
        return new User(keycloakId, name, surname, requireValidPhone(phone));
    }

    public void changePhone(String newPhone) {
        this.phone = requireValidPhone(newPhone);
    }

    private static String requireValidPhone(String phone) {
        if (phone == null || !phone.matches(PHONE_FORMAT)) {
            throw new IllegalArgumentException("Phone must match +7XXXXXXXXXX");
        }
        return phone;
    }

    public Wallet openWallet(){
        if (this.wallet != null) throw new WalletAlreadyExistException("Wallet is already opened");
        this.wallet = Wallet.forUser();
        return this.wallet;
    }

    public String nameForHistory(){
        return this.name + " " + this.surname.charAt(0) + ".";
    }

    @Column(name = "keycloak_id", nullable = false, unique = true, updatable = false)
    private UUID keycloakId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "surname", nullable = false)
    private String surname;

    @Column(name = "phone", nullable = false, unique = true)
    private String phone;

    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "wallet_id", referencedColumnName = "id")
    private Wallet wallet;

    @Version
    @Column(nullable = false)
    private Long version;
}
