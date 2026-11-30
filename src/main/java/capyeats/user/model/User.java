package capyeats.user.model;

import capyeats.address.model.Address;
import capyeats.common.BaseEntity;
import capyeats.order.model.Order;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.util.HashSet;
import java.util.Set;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@DynamicUpdate
@Table(name = "users")
public class User extends BaseEntity {
    @Column(unique = true, nullable = false)
    private String username;
    @Column(name = "profile_picture", nullable = false)
    private String profilePicture;
    @Column
    private String fullName;
    @Column(unique = true, nullable = false)
    private String email;
    @Column(nullable = false)
    private String password;
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private UserRole role;
    @Column
    private String address;
    @Column(name = "phone_number")
    private String phoneNumber;
    @Column(nullable = false)
    private boolean active;


    @OneToMany(mappedBy="user", fetch = FetchType.EAGER)
    @OrderBy("createdAt")
    private Set<Order> orders = new HashSet<>();

    @OneToMany(mappedBy = "user")
    @OrderBy("createdAt")
    private Set<Address> addresses = new HashSet<>();
}
