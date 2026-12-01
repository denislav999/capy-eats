package capyeats.web;

import capyeats.address.model.Address;
import capyeats.address.model.AddressType;
import capyeats.address.repository.AddressRepository;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.repository.KitchenRepository;
import capyeats.menu.model.MenuItem;
import capyeats.menu.repository.MenuItemRepository;
import capyeats.order.model.OrderStatus;
import capyeats.order.model.PaymentStatus;
import capyeats.order.repository.OrderRepository;
import capyeats.user.model.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CheckoutHttpTest extends CapyEatsHttpTest {

    @Autowired
    KitchenRepository kitchens;

    @Autowired
    MenuItemRepository menu;

    @Autowired
    AddressRepository addresses;

    @Autowired
    OrderRepository orders;

    @Test
    void createsCashOrderFromCartAndDisplaysItInOrderHistory() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var owner = account("testowner", UserRole.KITCHEN_OWNER);
        var kitchen = kitchens.saveAndFlush(Kitchen.builder()
                .name("Test Kitchen").owner(owner).isOpen(true).deliveryFee(new BigDecimal("2.50")).build());
        var dish = menu.saveAndFlush(MenuItem.builder().kitchen(kitchen)
                .name("Soup").price(new BigDecimal("10.00")).isAvailable(true).build());
        var address = addresses.saveAndFlush(Address.builder().user(customer).label("Home")
                .addressType(AddressType.HOME).city("Sofia").postalCode("1000").street("Vitosha")
                .streetNumber("12").build());

        var session = new MockHttpSession();
        var signedIn = user(principal(customer));
        mvc.perform(post("/kitchens/{kitchen}/items/{item}/cart", kitchen.getId(), dish.getId())
                        .with(signedIn).session(session).with(csrf()))
                .andExpect(redirectedUrl("/kitchens/" + kitchen.getId()))
                .andExpect(flash().attribute("cartMessage", "Added to cart."));
        mvc.perform(get("/checkout").with(signedIn).session(session))
                .andExpect(view().name("checkout"))
                .andExpect(model().attributeExists("quote", "addresses"));

        mvc.perform(post("/checkout").with(signedIn).session(session).with(csrf())
                        .param("addressId", address.getId().toString()).param("quotedTotal", "10.00"))
                .andExpect(view().name("checkout"))
                .andExpect(model().attribute("checkoutError", "Your total has changed. Review it before placing your order."));
        assertThat(orders.findAllByUser_IdOrderByCreatedAtDesc(customer.getId())).isEmpty();

        var placed = mvc.perform(post("/checkout").with(signedIn).session(session).with(csrf())
                        .param("addressId", address.getId().toString()).param("quotedTotal", "12.50"))
                .andExpect(redirectedUrl("/checkout/complete"))
                .andExpect(flash().attributeExists("orderId")).andReturn();

        assertThat(orders.findAllByUser_IdOrderByCreatedAtDesc(customer.getId())).singleElement()
                .satisfies(order -> {
                    assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CREATED);
                    assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
                    assertThat(order.getTotalPrice()).isEqualByComparingTo("12.50");
                    assertThat(order.getDeliveryAddress()).contains("Vitosha", "Sofia");
                });
        mvc.perform(get("/checkout/complete").with(signedIn).session(session).flashAttrs(placed.getFlashMap()))
                .andExpect(view().name("checkout-complete"));
        mvc.perform(get("/profile/orders").with(signedIn))
                .andExpect(view().name("orders"))
                .andExpect(model().attributeExists("orders"));
    }

    @Test
    void checkoutHandlesEmptyCartAndMissingConfirmation() throws Exception {
        var signedIn = user(principal(account("customer1", UserRole.USER)));
        mvc.perform(get("/checkout").with(signedIn)).andExpect(view().name("checkout"))
                .andExpect(model().attributeExists("checkoutError"));
        mvc.perform(get("/checkout/complete").with(signedIn)).andExpect(redirectedUrl("/cart"));
    }
}
