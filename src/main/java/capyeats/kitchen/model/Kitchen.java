package capyeats.kitchen.model;

import capyeats.common.BaseEntity;
import capyeats.menu.model.MenuItem;
import capyeats.order.model.Order;
import capyeats.user.model.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "kitchens")
public class Kitchen extends BaseEntity {
    @NotBlank
    @Size(max = 100)
    @Column(nullable = false, unique = true)
    private String name;

    @Column
    private Float rating;

    @Column
    private Integer reviewsCount;

    @Size(max = 150)
    @Column(length = 150)
    private String description;

    @Min(5)
    @Max(120)
    @Column
    private Integer deliveryTime;

    @Column(nullable = false)
    private boolean isOpen;

    @DecimalMin("0.00")
    @Digits(integer = 4, fraction = 2)
    @Column(precision = 6, scale = 2)
    private BigDecimal deliveryFee;

    @OneToMany(mappedBy="kitchen")
    private List<MenuItem> menu;

    @OneToMany(mappedBy="kitchen")
    private List<Order> orders;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, unique = true)
    private User owner;
}
