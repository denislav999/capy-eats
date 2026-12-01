package capyeats.web;

import capyeats.cart.model.Cart;
import capyeats.cart.service.CartService;
import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.service.KitchenService;
import capyeats.kitchen.service.KitchenSort;
import capyeats.menu.model.MenuItem;
import capyeats.menu.service.MenuItemService;
import capyeats.review.KitchenReviewService;
import capyeats.security.UserData;
import capyeats.web.dto.WriteReviewRequest;
import feign.FeignException;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
public class MainController {
    private final KitchenService kitchenService;
    private final MenuItemService menuItemService;
    private final CartService cartService;
    private final KitchenReviewService kitchenReviewService;

    public MainController(KitchenService kitchenService, MenuItemService menuItemService, CartService cartService,
                          KitchenReviewService kitchenReviewService) {
        this.kitchenService = kitchenService;
        this.menuItemService = menuItemService;
        this.cartService = cartService;
        this.kitchenReviewService = kitchenReviewService;
    }

    @GetMapping("/home")
    public String home(@RequestParam(name = "sort", defaultValue = "top-rated") String sort, Model model) {
        KitchenSort selectedSort = KitchenSort.fromParam(sort);
        var listing = kitchenService.getKitchenListing();
        model.addAttribute("kitchens", selectedSort.order(listing.kitchens()));
        model.addAttribute("sort", selectedSort.slug());
        model.addAttribute("ratingsAvailable", listing.ratingsAvailable());
        return "home";
    }

    @GetMapping("/kitchens/{id}")
    public String kitchen(@PathVariable("id") UUID kitchenId, Model model) {
        model.addAttribute("kitchen", kitchenService.getKitchenById(kitchenId));
        model.addAttribute("menuItems", menuItemService.getAvailableMenuItems(kitchenId));
        try {
            model.addAttribute("reviews", kitchenReviewService.getReviewsForKitchen(kitchenId));
        } catch (FeignException exception) {
            model.addAttribute("reviewError", "Could not load reviews. Try again later.");
        }
        return "customer-kitchen";
    }

    @GetMapping("/kitchens/{kitchenId}/reviews/new")
    public String writeReview(@PathVariable("kitchenId") UUID kitchenId, Model model) {
        return reviewForm(kitchenService.getKitchenById(kitchenId), model);
    }

    @PostMapping("/kitchens/{kitchenId}/reviews")
    public String createReview(@PathVariable("kitchenId") UUID kitchenId,
                               @Valid @ModelAttribute("reviewForm") WriteReviewRequest request,
                               BindingResult bindingResult, @AuthenticationPrincipal UserData userData,
                               Model model, RedirectAttributes redirectAttributes) {
        Kitchen kitchen = kitchenService.getKitchenById(kitchenId);
        if (bindingResult.hasErrors()) {
            model.addAttribute("reviewError", bindingResult.getAllErrors().get(0).getDefaultMessage());
            return reviewForm(kitchen, model);
        }

        try {
            kitchenReviewService.createReview(kitchenId, userData.getUserId(), request.rating(), request.comment());
        } catch (FeignException exception) {
            model.addAttribute("reviewError", "Could not post your review. Try again later.");
            return reviewForm(kitchen, model);
        }

        redirectAttributes.addAttribute("kitchenId", kitchenId);
        redirectAttributes.addFlashAttribute("reviewMessage", "Review posted.");
        return "redirect:/kitchens/{kitchenId}#reviews";
    }

    private String reviewForm(Kitchen kitchen, Model model) {
        model.addAttribute("kitchenId", kitchen.getId());
        model.addAttribute("kitchenName", kitchen.getName());
        return "review-form";
    }

    @PostMapping("/kitchens/{kitchenId}/items/{itemId}/cart")
    public String addToCart(@PathVariable("kitchenId") UUID kitchenId,
                            @PathVariable("itemId") UUID itemId,
                            RedirectAttributes redirectAttributes) {
        Kitchen kitchen = kitchenService.getKitchenById(kitchenId);
        MenuItem menuItem = menuItemService.getMenuItem(kitchenId, itemId);

        if (!kitchen.isOpen()) {
            redirectAttributes.addFlashAttribute("cartError", "This kitchen is paused.");
        } else if (!menuItem.isAvailable()) {
            redirectAttributes.addFlashAttribute("cartError", "This dish is unavailable.");
        } else if (!cartService.addItem(menuItem, 1)) {
            redirectAttributes.addFlashAttribute("cartError", "Your cart contains dishes from another kitchen. Remove them before adding this dish.");
        } else {
            redirectAttributes.addFlashAttribute("cartMessage", "Added to cart.");
        }

        return "redirect:/kitchens/" + kitchenId;
    }

    @GetMapping("/cart")
    public String cart(Model model) {
        Cart cart = cartService.getCart();
        model.addAttribute("cartItems", cart.getItems());
        model.addAttribute("totalPrice", cart.getTotalPrice());
        return "cart";
    }

    @PostMapping("/cart/items/{itemId}/remove")
    public String removeFromCart(@PathVariable("itemId") UUID itemId) {
        cartService.removeItem(itemId);
        return "redirect:/cart";
    }
}
