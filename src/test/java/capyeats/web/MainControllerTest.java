package capyeats.web;

import capyeats.cart.model.Cart;
import capyeats.cart.model.CartItem;
import capyeats.cart.service.CartService;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.service.KitchenService;
import capyeats.kitchen.service.KitchenService.KitchenCard;
import capyeats.kitchen.service.KitchenService.KitchenListing;
import capyeats.menu.model.MenuItem;
import capyeats.menu.service.MenuItemService;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class MainControllerTest {
    private final UUID customerId = UUID.randomUUID();
    private final UUID kitchenId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();
    private final KitchenService kitchens = mock(KitchenService.class);
    private final MenuItemService menuItems = mock(MenuItemService.class);
    private final CartService cart = mock(CartService.class);
    private final KitchenReviewService reviews = mock(KitchenReviewService.class);
    private final Kitchen kitchen = Kitchen.builder().name("Garden Kitchen").isOpen(true).build();
    private final MenuItem dish = MenuItem.builder().kitchen(kitchen).name("Soup")
            .price(new BigDecimal("4.50")).isAvailable(true).build();

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(kitchen, "id", kitchenId);
        when(kitchens.getKitchenById(kitchenId)).thenReturn(kitchen);
        when(menuItems.getMenuItem(kitchenId, itemId)).thenReturn(dish);

        UserData customer = new UserData(customerId, "customer", "", UserRole.USER, true);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(customer, null, customer.getAuthorities()));
        mvc = MockMvcBuilders.standaloneSetup(new MainController(kitchens, menuItems, cart, reviews))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setViewResolvers(new InternalResourceViewResolver("/WEB-INF/views/", ".html"))
                .build();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void showsTheKitchensForEachHomeTab() throws Exception {
        var topRated = new KitchenCard(UUID.randomUUID(), "Top Rated Kitchen", true, 30, new BigDecimal("2.50"),
                Instant.parse("2026-01-01T10:00:00Z"), 5.0, 3);
        var free = new KitchenCard(UUID.randomUUID(), "Free Delivery Kitchen", true, 25, BigDecimal.ZERO,
                Instant.parse("2026-02-01T10:00:00Z"), 4.5, 2);
        var newest = new KitchenCard(UUID.randomUUID(), "Newest Kitchen", true, 40, new BigDecimal("3.00"),
                Instant.parse("2026-03-01T10:00:00Z"), null, 0);
        when(kitchens.getKitchenListing()).thenReturn(new KitchenListing(List.of(newest, free, topRated), true));

        mvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andExpect(view().name("home"))
                .andExpect(model().attribute("sort", "top-rated"))
                .andExpect(model().attribute("kitchens", List.of(topRated, free, newest)))
                .andExpect(model().attribute("ratingsAvailable", true));
        mvc.perform(get("/home").param("sort", "free-delivery"))
                .andExpect(model().attribute("sort", "free-delivery"))
                .andExpect(model().attribute("kitchens", List.of(free)));
        mvc.perform(get("/home").param("sort", "newest"))
                .andExpect(model().attribute("sort", "newest"))
                .andExpect(model().attribute("kitchens", List.of(newest, free, topRated)));
    }

    @Test
    void showsTheCustomerKitchenMenuAndReviews() throws Exception {
        var kitchenReviews = List.of(new KitchenReviewView(UUID.randomUUID(), "Reviewer", 5, "Tasty"));
        when(menuItems.getAvailableMenuItems(kitchenId)).thenReturn(List.of(dish));
        when(reviews.getReviewsForKitchen(kitchenId)).thenReturn(kitchenReviews);

        mvc.perform(get("/kitchens/{id}", kitchenId))
                .andExpect(status().isOk())
                .andExpect(view().name("customer-kitchen"))
                .andExpect(model().attribute("kitchen", kitchen))
                .andExpect(model().attribute("menuItems", List.of(dish)))
                .andExpect(model().attribute("reviews", kitchenReviews));
    }

    @Test
    void keepsTheMenuAvailableWhenReviewsCannotBeLoaded() throws Exception {
        when(menuItems.getAvailableMenuItems(kitchenId)).thenReturn(List.of(dish));
        when(reviews.getReviewsForKitchen(kitchenId)).thenThrow(FeignException.ServiceUnavailable.class);

        mvc.perform(get("/kitchens/{id}", kitchenId))
                .andExpect(status().isOk())
                .andExpect(view().name("customer-kitchen"))
                .andExpect(model().attribute("menuItems", List.of(dish)))
                .andExpect(model().attributeDoesNotExist("reviews"))
                .andExpect(model().attributeExists("reviewError"));
    }

    @Test
    void addsAnAvailableDishAndReportsACartKitchenConflict() throws Exception {
        when(cart.addItem(dish, 1)).thenReturn(true, false);

        mvc.perform(post("/kitchens/{kitchenId}/items/{itemId}/cart", kitchenId, itemId))
                .andExpect(redirectedUrl("/kitchens/" + kitchenId))
                .andExpect(flash().attribute("cartMessage", "Added to cart."));
        mvc.perform(post("/kitchens/{kitchenId}/items/{itemId}/cart", kitchenId, itemId))
                .andExpect(redirectedUrl("/kitchens/" + kitchenId))
                .andExpect(flash().attributeExists("cartError"))
                .andExpect(flash().attributeCount(1));
    }

    @Test
    void cannotAddUnavailableDishesOrOrderFromAPausedKitchen() throws Exception {
        kitchen.setOpen(false);
        mvc.perform(post("/kitchens/{kitchenId}/items/{itemId}/cart", kitchenId, itemId))
                .andExpect(redirectedUrl("/kitchens/" + kitchenId))
                .andExpect(flash().attribute("cartError", "This kitchen is paused."));

        kitchen.setOpen(true);
        dish.setAvailable(false);
        mvc.perform(post("/kitchens/{kitchenId}/items/{itemId}/cart", kitchenId, itemId))
                .andExpect(redirectedUrl("/kitchens/" + kitchenId))
                .andExpect(flash().attribute("cartError", "This dish is unavailable."));
        verifyNoInteractions(cart);
    }

    @Test
    void showsCartContentsAndDelegatesRemoval() throws Exception {
        Cart currentCart = new Cart();
        currentCart.getItems().add(new CartItem(dish, 2));
        when(cart.getCart()).thenReturn(currentCart);

        mvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(view().name("cart"))
                .andExpect(model().attribute("cartItems", currentCart.getItems()))
                .andExpect(model().attribute("totalPrice", new BigDecimal("9.00")));
        mvc.perform(post("/cart/items/{itemId}/remove", itemId))
                .andExpect(redirectedUrl("/cart"));
        verify(cart).removeItem(itemId);
    }

    @Test
    void showsTheReviewFormAndPostsUsingTheSignedInCustomersId() throws Exception {
        mvc.perform(get("/kitchens/{kitchenId}/reviews/new", kitchenId))
                .andExpect(status().isOk())
                .andExpect(view().name("review-form"))
                .andExpect(model().attribute("kitchenId", kitchenId))
                .andExpect(model().attribute("kitchenName", "Garden Kitchen"));
        mvc.perform(post("/kitchens/{kitchenId}/reviews", kitchenId)
                        .param("rating", "4").param("comment", "Enjoyed it"))
                .andExpect(redirectedUrl("/kitchens/" + kitchenId + "#reviews"))
                .andExpect(flash().attribute("reviewMessage", "Review posted."));
        verify(reviews).createReview(kitchenId, customerId, 4, "Enjoyed it");
    }

    @Test
    void redisplaysReviewFormWhenRatingIsOutOfRange() throws Exception {
        mvc.perform(post("/kitchens/{kitchenId}/reviews", kitchenId).param("rating", "6"))
                .andExpect(status().isOk())
                .andExpect(view().name("review-form"))
                .andExpect(model().attribute("kitchenId", kitchenId))
                .andExpect(model().attributeHasFieldErrors("reviewForm", "rating"))
                .andExpect(model().attributeExists("reviewError"));

        verifyNoInteractions(reviews);
    }
}
