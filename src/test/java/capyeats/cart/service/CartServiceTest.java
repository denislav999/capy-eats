package capyeats.cart.service;

import capyeats.cart.model.CartItem;
import capyeats.kitchen.model.Kitchen;
import capyeats.menu.model.MenuItem;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CartServiceTest {
    private final CartService cart = new CartService();

    @Test
    void mergesDishQuantitiesAndUpdatesThePrice() {
        Kitchen kitchen = kitchen();
        UUID dishId = UUID.randomUUID();
        MenuItem original = dish(kitchen, dishId, "9.50");
        MenuItem updated = dish(kitchen, dishId, "10.00");

        assertThat(cart.addItem(original, 1)).isTrue();
        assertThat(cart.addItem(updated, 2)).isTrue();
        assertThat(cart.getCart().getItems()).singleElement().satisfies(item -> {
            assertThat(item.getMenuItem()).isSameAs(updated);
            assertThat(item.getQuantity()).isEqualTo(3);
        });
        assertThat(cart.getCart().getTotalPrice()).isEqualByComparingTo("30.00");
    }

    @Test
    void refusesMixingKitchensUntilTheCartIsEmpty() {
        MenuItem firstDish = dish(kitchen(), UUID.randomUUID(), "9.50");
        MenuItem otherKitchenDish = dish(kitchen(), UUID.randomUUID(), "4.00");

        cart.addItem(firstDish, 2);
        assertThat(cart.addItem(otherKitchenDish, 1)).isFalse();
        cart.removeItem(otherKitchenDish.getId());
        assertThat(cart.getCart().getItems()).extracting(CartItem::getMenuItem).containsExactly(firstDish);

        cart.removeItem(firstDish.getId());
        assertThat(cart.addItem(otherKitchenDish, 1)).isTrue();
        assertThat(cart.getCart().getItems()).extracting(CartItem::getMenuItem).containsExactly(otherKitchenDish);
    }

    @Test
    void protectsCartItemsFromSnapshotChangesAndClearsOnlyAfterCheckoutSucceeds() {
        MenuItem item = dish(kitchen(), UUID.randomUUID(), "7.20");
        cart.addItem(item, 2);
        cart.getCart().getItems().get(0).setQuantity(20);

        assertThatThrownBy(() -> cart.checkout(snapshot -> {
            assertThat(snapshot.getTotalPrice()).isEqualByComparingTo("14.40");
            throw new IllegalStateException("Order rejected");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(cart.getCart().getTotalPrice()).isEqualByComparingTo("14.40");

        BigDecimal checkedOutTotal = cart.checkout(snapshot -> snapshot.getTotalPrice());
        assertThat(checkedOutTotal).isEqualByComparingTo("14.40");
        assertThat(cart.getCart().getItems()).isEmpty();
    }

    private Kitchen kitchen() {
        Kitchen kitchen = new Kitchen();
        ReflectionTestUtils.setField(kitchen, "id", UUID.randomUUID());
        return kitchen;
    }

    private MenuItem dish(Kitchen kitchen, UUID id, String price) {
        MenuItem dish = MenuItem.builder().kitchen(kitchen).price(new BigDecimal(price)).build();
        ReflectionTestUtils.setField(dish, "id", id);
        return dish;
    }
}
