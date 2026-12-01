package capyeats.menu.model;

import capyeats.common.BaseEntity;
import capyeats.kitchen.model.Kitchen;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity(name = "manu_items")
public class MenuItem extends BaseEntity {

    @NotBlank
    @Size(max = 30)
    @Column(nullable = false)
    private String name;
    @NotNull
    @DecimalMin("0.01")
    @Digits(integer = 4, fraction = 2)
    @Column(nullable = false)
    private BigDecimal price;
    @Column(nullable = false, name = "is_available")
    private boolean isAvailable = true;

    @NotNull
    @ManyToOne
    private Kitchen kitchen;
}
