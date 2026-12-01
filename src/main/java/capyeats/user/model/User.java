package capyeats.user.model;

import capyeats.address.model.Address;
import capyeats.common.BaseEntity;
import capyeats.order.model.Order;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
    @NotBlank
    @Size(min = 6, max = 26)
    @Column(unique = true, nullable = false)
    private String username;
    @NotNull
    @Column(name = "profile_picture", nullable = false)
    private String profilePicture;
    @Size(max = 100)
    @Column
    private String fullName;
    @NotBlank
    @Email
    @Size(max = 40)
    @Column(unique = true, nullable = false)
    private String email;
    @NotBlank
    @Column(nullable = false)
    private String password;
    @NotNull
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private UserRole role;
    @Column
    private String address;
    @Size(max = 32)
    @Pattern(regexp = "(?:|(?=.*[0-9])\\+?[0-9(). -]+)")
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
