package capyeats.address.model;

import capyeats.common.BaseEntity;
import capyeats.user.model.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

@Builder
@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "address")
public class Address extends BaseEntity {
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotBlank
    @Size(min = 3, max = 20)
    @Column(nullable = false)
    private String label;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, name = "address_type")
    private AddressType addressType;

    @NotBlank
    @Size(max = 30)
    @Column(nullable = false)
    private String city;

    @NotBlank
    @Pattern(regexp = "[0-9]{4}")
    @Column(name = "postal_code", nullable = false)
    private String postalCode;

    @NotBlank
    @Size(max = 30)
    @Column(nullable = false)
    private String street;

    @NotBlank
    @Size(max = 10)
    @Column(name = "street_number", nullable = false)
    private String streetNumber;

    @Size(max = 20)
    @Column
    private String apartment;
}
