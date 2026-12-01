package capyeats.web;

import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.service.KitchenService;
import capyeats.menu.model.MenuItem;
import capyeats.menu.service.MenuItemService;
import capyeats.order.model.Order;
import capyeats.order.model.OrderStatus;
import capyeats.order.service.OrderService;
import capyeats.review.KitchenReviewService;
import capyeats.review.KitchenReviewService.KitchenReviewView;
import capyeats.security.UserData;
import capyeats.user.model.UserRole;
import feign.FeignException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class KitchenOwnerControllerTest {
    private final UUID ownerId = UUID.randomUUID();
    private final UUID kitchenId = UUID.randomUUID();
    private final KitchenService kitchens = mock(KitchenService.class);
    private final MenuItemService menuItems = mock(MenuItemService.class);
    private final OrderService orders = mock(OrderService.class);
    private final KitchenReviewService reviews = mock(KitchenReviewService.class);

    private MockMvc mvc;
    private Kitchen kitchen;

    @BeforeEach
    void setUp() {
        kitchen = Kitchen.builder()
                .name("Garden Kitchen")
                .deliveryFee(new BigDecimal("2.50"))
                .deliveryTime(35)
                .isOpen(true)
                .build();
        ReflectionTestUtils.setField(kitchen, "id", kitchenId);
        when(kitchens.getKitchenByUserId(ownerId)).thenReturn(kitchen);

        UserData owner = new UserData(ownerId, "kitchen-owner", "", UserRole.KITCHEN_OWNER, true);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner, null, owner.getAuthorities()));
        mvc = MockMvcBuilders.standaloneSetup(new KitchenOwnerController(kitchens, menuItems, orders, reviews))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setViewResolvers(new InternalResourceViewResolver("/WEB-INF/views/", ".html"))
                .build();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void showsTheSignedInOwnersKitchenAndOverviewCounts() throws Exception {
        var recentOrders = List.of(Order.builder().orderStatus(OrderStatus.CREATED).build());
        when(orders.getLast3OrdersByKitchenId(kitchenId)).thenReturn(recentOrders);
        when(menuItems.getActiveDishesCount(kitchenId)).thenReturn(4);
        when(orders.getPreparingOrdersCountByKitchenId(kitchenId)).thenReturn(2);
        when(orders.getNewOrdersCountByKitchenId(kitchenId)).thenReturn(1);

        mvc.perform(get("/kitchen-overview"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-overview"))
                .andExpect(model().attribute("kitchen", kitchen))
                .andExpect(model().attribute("orders", recentOrders))
                .andExpect(model().attribute("availableDishes", 4))
                .andExpect(model().attribute("preparingOrders", 2))
                .andExpect(model().attribute("newOrders", 1));
    }

    @Test
    void displaysMenuAndRedisplaysItWhenDishCreationIsInvalid() throws Exception {
        var existing = List.of(MenuItem.builder().name("Soup").build());
        when(menuItems.getAllMenuItems(kitchenId)).thenReturn(existing);

        mvc.perform(get("/kitchen-menu"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-menu"))
                .andExpect(model().attribute("menuItems", existing))
                .andExpect(model().attributeExists("menuItemRequest"));

        mvc.perform(post("/kitchen-menu").param("name", "").param("price", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-menu"))
                .andExpect(model().attribute("menuItems", existing))
                .andExpect(model().attributeHasFieldErrors("menuItemRequest", "name", "price"));
        verify(menuItems, never()).createMenuItem(any(), any());
    }

    @Test
    void createsAndUpdatesDishesInTheOwnersKitchen() throws Exception {
        UUID itemId = UUID.randomUUID();
        mvc.perform(post("/kitchen-menu").param("name", "Ramen").param("price", "8.50").param("available", "true"))
                .andExpect(redirectedUrl("/kitchen-menu"));
        verify(menuItems).createMenuItem(eq(kitchen), argThat(dish ->
                dish.getName().equals("Ramen") && dish.getPrice().equals(new BigDecimal("8.50")) && dish.isAvailable()));

        mvc.perform(post("/kitchen-menu/{itemId}", itemId).param("name", "Spicy Ramen").param("price", "9.50"))
                .andExpect(redirectedUrl("/kitchen-menu"));
        verify(menuItems).updateMenuItem(eq(kitchenId), eq(itemId), argThat(dish ->
                dish.getName().equals("Spicy Ramen") && dish.getPrice().equals(new BigDecimal("9.50"))));
    }

    @Test
    void retainsTheEditingDishWhenItsUpdateIsInvalid() throws Exception {
        UUID itemId = UUID.randomUUID();
        mvc.perform(post("/kitchen-menu/{itemId}", itemId).param("name", "Soup").param("price", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-menu"))
                .andExpect(model().attribute("editItemId", itemId))
                .andExpect(model().attributeHasFieldErrors("editMenuItemRequest", "price"));

        verify(menuItems).getMenuItem(kitchenId, itemId);
        verify(menuItems, never()).updateMenuItem(any(), any(), any());
    }

    @Test
    void explainsWhenAnOrderedDishCannotBeDeleted() throws Exception {
        UUID itemId = UUID.randomUUID();
        when(menuItems.deleteMenuItem(kitchenId, itemId)).thenReturn(false);

        mvc.perform(post("/kitchen-menu/{itemId}/delete", itemId))
                .andExpect(redirectedUrl("/kitchen-menu"))
                .andExpect(flash().attributeExists("menuError"));
        verify(menuItems).deleteMenuItem(kitchenId, itemId);
    }

    @Test
    void prefillsSettingsAndRejectsAnExistingKitchenName() throws Exception {
        when(kitchens.existsKitchenName("Taken Kitchen", ownerId)).thenReturn(true);

        mvc.perform(get("/kitchen-settings"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("kitchenSettingsRequest", allOf(
                        hasProperty("name", is("Garden Kitchen")),
                        hasProperty("deliveryTime", is(35)),
                        hasProperty("deliveryFee", is(new BigDecimal("2.50"))),
                        hasProperty("open", is(true)))));

        mvc.perform(post("/kitchen-settings").param("name", " Taken Kitchen ").param("open", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-settings"))
                .andExpect(model().attributeHasFieldErrorCode("kitchenSettingsRequest", "name", "kitchen.name.duplicate"));
        verify(kitchens, never()).updateSettings(any(), any());
    }

    @Test
    void savesValidSettingsForTheSignedInOwner() throws Exception {
        mvc.perform(post("/kitchen-settings")
                        .param("name", "New Kitchen").param("deliveryTime", "45").param("open", "false"))
                .andExpect(redirectedUrl("/kitchen-settings"))
                .andExpect(flash().attributeExists("settingsMessage"));

        verify(kitchens).updateSettings(eq(ownerId), argThat(settings ->
                settings.getName().equals("New Kitchen") && settings.getDeliveryTime().equals(45) && !settings.getOpen()));
    }

    @Test
    void listsKitchenOrdersAndDelegatesStatusChangesUsingTheOwnerId() throws Exception {
        var currentOrders = List.of(Order.builder().orderStatus(OrderStatus.CREATED).build());
        UUID orderId = UUID.randomUUID();
        when(orders.getOrdersByKitchenId(kitchenId)).thenReturn(currentOrders);

        mvc.perform(get("/kitchen-orders"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-orders"))
                .andExpect(model().attribute("orders", currentOrders));
        mvc.perform(post("/kitchen-orders/{orderId}/status", orderId).param("status", "PREPARING"))
                .andExpect(redirectedUrl("/kitchen-orders"));
        verify(orders).changeOrderStatus(ownerId, orderId, OrderStatus.PREPARING);
    }

    @Test
    void listsAndDeletesReviewsWithinTheOwnersKitchen() throws Exception {
        UUID reviewId = UUID.randomUUID();
        var kitchenReviews = List.of(new KitchenReviewView(reviewId, "Reviewer", 5, "Tasty"));
        when(reviews.getReviewsForKitchen(kitchenId)).thenReturn(kitchenReviews);

        mvc.perform(get("/kitchen-reviews"))
                .andExpect(status().isOk())
                .andExpect(view().name("kitchen-reviews"))
                .andExpect(model().attribute("reviews", kitchenReviews));
        mvc.perform(post("/kitchen-reviews/{reviewId}/delete", reviewId))
                .andExpect(redirectedUrl("/kitchen-reviews"))
                .andExpect(flash().attribute("reviewMessage", "Review deleted."));
        verify(reviews).deleteReviewByKitchen(kitchenId, reviewId);
    }

    @Test
    void reportsWhenAReviewIsNoLongerAvailableForDeletion() throws Exception {
        UUID reviewId = UUID.randomUUID();
        doThrow(FeignException.NotFound.class).when(reviews).deleteReviewByKitchen(kitchenId, reviewId);

        mvc.perform(post("/kitchen-reviews/{reviewId}/delete", reviewId))
                .andExpect(redirectedUrl("/kitchen-reviews"))
                .andExpect(flash().attribute("reviewError", "This review is no longer available."));
    }
}
