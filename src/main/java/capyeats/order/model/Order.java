package capyeats.order.model;

import capyeats.common.BaseEntity;
import capyeats.kitchen.model.Kitchen;
import capyeats.user.model.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.*;

import java.math.BigDecimal;
import java.util.Set;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Getter
@Setter
@Table(name = "orders")
public class Order extends BaseEntity {

    @ManyToOne
    private User user;

    @ManyToOne
    private Kitchen kitchen;

    @OneToMany(mappedBy="order")
    private Set<OrderItem> orderItems;

    @NotNull
    @PositiveOrZero
    @Column(nullable = false)
    private BigDecimal totalPrice;

    @PositiveOrZero
    @Digits(integer = 4, fraction = 2)
    @Column(precision = 6, scale = 2)
    private BigDecimal deliveryFee;

    @Column
    private String deliveryAddress;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    @NotNull
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private OrderStatus orderStatus;
    @NotNull
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
}
