package capyeats.order.service;

import capyeats.address.model.Address;
import capyeats.address.repository.AddressRepository;
import capyeats.cart.model.Cart;
import capyeats.cart.model.CartItem;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.menu.model.MenuItem;
import capyeats.menu.service.MenuItemService;
import capyeats.order.repository.OrderItemRepository;
import capyeats.order.repository.OrderRepository;
import capyeats.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CheckoutServiceTest {
    @Mock private KitchenRepository kitchens;
    @Mock private MenuItemService menu;
    @Mock private AddressRepository addresses;
    @Mock private UserRepository users;
    @Mock private OrderRepository orders;
    @Mock private OrderItemRepository orderItems;

    private final UUID kitchenId = UUID.randomUUID();
    private final UUID dishId = UUID.randomUUID();
    private final Kitchen kitchen = Kitchen.builder().isOpen(true).build();
    private CheckoutService checkout;
    private Cart cart;

    @BeforeEach
    void setUp() {
        checkout = new CheckoutService(kitchens, menu, addresses, users, orders, orderItems);
        ReflectionTestUtils.setField(kitchen, "id", kitchenId);
        cart = new Cart();
        cart.getItems().add(new CartItem(dish("Old dish", "8.00"), 2));
    }

    @Test
    void recalculatesTheQuoteUsingTheCurrentMenuAndDefaultsToFreeDelivery() {
        MenuItem currentDish = dish("Current dish", "9.25");
        when(kitchens.findById(kitchenId)).thenReturn(Optional.of(kitchen));
        when(menu.getAvailableMenuItems(kitchenId)).thenReturn(List.of(currentDish));

        CheckoutService.Quote quote = checkout.quote(cart);

        assertThat(quote.kitchen()).isSameAs(kitchen);
        assertThat(quote.subtotal()).isEqualByComparingTo("18.50");
        assertThat(quote.deliveryFee()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(quote.total()).isEqualByComparingTo("18.50");
        assertThat(quote.items()).singleElement().satisfies(item -> {
            assertThat(item.getMenuItem()).isSameAs(currentDish);
            assertThat(item.getQuantity()).isEqualTo(2);
        });
        assertThat(cart.getTotalPrice()).isEqualByComparingTo("16.00");
    }

    @Test
    void rejectsEmptyCartBeforeLookingUpTheKitchen() {
        assertThatThrownBy(() -> checkout.quote(new Cart()))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessage("Your cart is empty.");
        verifyNoInteractions(kitchens, menu);
    }

    @Test
    void rejectsMissingKitchen() {
        when(kitchens.findById(kitchenId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> checkout.quote(cart))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessageContaining("no longer available");
        verifyNoInteractions(menu);
    }

    @Test
    void rejectsPausedKitchen() {
        kitchen.setOpen(false);
        when(kitchens.findById(kitchenId)).thenReturn(Optional.of(kitchen));

        assertThatThrownBy(() -> checkout.quote(cart))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessageContaining("paused");
        verifyNoInteractions(menu);
    }

    @Test
    void rejectsADishNoLongerOnTheAvailableMenu() {
        when(kitchens.findById(kitchenId)).thenReturn(Optional.of(kitchen));
        when(menu.getAvailableMenuItems(kitchenId)).thenReturn(List.of());

        assertThatThrownBy(() -> checkout.quote(cart))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessageContaining("Remove Old dish");
    }

    @Test
    void rejectsInvalidCartQuantity() {
        cart.getItems().get(0).setQuantity(0);
        when(kitchens.findById(kitchenId)).thenReturn(Optional.of(kitchen));
        when(menu.getAvailableMenuItems(kitchenId)).thenReturn(List.of(dish("Current dish", "9.25")));

        assertThatThrownBy(() -> checkout.quote(cart))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessageContaining("invalid quantity");
    }

    @Test
    void rejectsMissingAddressSelectionWithoutWriting() {
        assertThatThrownBy(() -> checkout.placeOrder(UUID.randomUUID(), null, cart, BigDecimal.TEN))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessage("Choose a delivery address.");
        verifyNoInteractions(addresses, orders, orderItems);
    }

    @Test
    void rejectsAddressNotOwnedByTheCustomerWithoutWriting() {
        UUID customerId = UUID.randomUUID();
        UUID addressId = UUID.randomUUID();
        when(addresses.findByIdAndUser_Id(addressId, customerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> checkout.placeOrder(customerId, addressId, cart, BigDecimal.TEN))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessage("Choose one of your saved delivery addresses.");
        verifyNoInteractions(kitchens, orders, orderItems);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "16.00")
    void rejectsMissingOrOutdatedTotalWithoutWriting(String total) {
        UUID customerId = UUID.randomUUID();
        UUID addressId = UUID.randomUUID();
        when(addresses.findByIdAndUser_Id(addressId, customerId)).thenReturn(Optional.of(new Address()));
        when(kitchens.findById(kitchenId)).thenReturn(Optional.of(kitchen));
        when(menu.getAvailableMenuItems(kitchenId)).thenReturn(List.of(dish("Current dish", "9.25")));
        BigDecimal quotedTotal = total == null ? null : new BigDecimal(total);

        assertThatThrownBy(() -> checkout.placeOrder(customerId, addressId, cart, quotedTotal))
                .isInstanceOf(CheckoutService.CheckoutException.class)
                .hasMessageContaining("total has changed");
        verifyNoInteractions(users, orders, orderItems);
    }

    private MenuItem dish(String name, String price) {
        MenuItem item = MenuItem.builder().kitchen(kitchen).name(name).price(new BigDecimal(price)).build();
        ReflectionTestUtils.setField(item, "id", dishId);
        return item;
    }
}
