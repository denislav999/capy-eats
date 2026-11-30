package capyeats.web;

import capyeats.kitchen.model.Kitchen;
import capyeats.kitchen.service.KitchenService;
import capyeats.menu.service.MenuItemService;
import capyeats.order.model.OrderStatus;
import capyeats.order.service.OrderService;
import capyeats.review.KitchenReviewService;
import capyeats.security.UserData;
import capyeats.web.dto.KitchenSettingsRequest;
import capyeats.web.dto.MenuItemRequest;
import feign.FeignException;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
public class KitchenOwnerController {
    private final KitchenService kitchenService;
    private final MenuItemService menuItemService;
    private final OrderService orderService;
    private final KitchenReviewService kitchenReviewService;

    public KitchenOwnerController(KitchenService kitchenService, MenuItemService menuItemService, OrderService orderService,
                                  KitchenReviewService kitchenReviewService) {
        this.kitchenService = kitchenService;
        this.menuItemService = menuItemService;
        this.orderService = orderService;
        this.kitchenReviewService = kitchenReviewService;
    }

    @GetMapping("/kitchen-overview")
    public String overview(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("orders", orderService.getLast3OrdersByKitchenId(kitchen.getId()));
        model.addAttribute("kitchen", kitchen);
        model.addAttribute("availableDishes", menuItemService.getActiveDishesCount(kitchen.getId()));
        model.addAttribute("preparingOrders", orderService.getPreparingOrdersCountByKitchenId(kitchen.getId()));
        model.addAttribute("newOrders", orderService.getNewOrdersCountByKitchenId(kitchen.getId()));
        return  "kitchen-overview";
    }

    @GetMapping("/kitchen-menu")
    public String menu(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        populateMenu(kitchen, model);
        model.addAttribute("menuItemRequest", new MenuItemRequest());
        return "kitchen-menu";
    }

    @PostMapping("/kitchen-menu")
    public String addMenuItem(
            @Valid @ModelAttribute("menuItemRequest") MenuItemRequest request,
            BindingResult bindingResult,
            @AuthenticationPrincipal UserData userData,
            Model model) {

        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());

        if (bindingResult.hasErrors()) {
            populateMenu(kitchen, model);
            return "kitchen-menu";
        }

        menuItemService.createMenuItem(kitchen, request);
        return "redirect:/kitchen-menu";
    }

    @PostMapping("/kitchen-menu/{itemId}")
    public String editMenuItem(
            @PathVariable("itemId") UUID itemId,
            @Valid @ModelAttribute("editMenuItemRequest") MenuItemRequest request,
            BindingResult bindingResult,
            @AuthenticationPrincipal UserData userData,
            Model model) {

        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        if (bindingResult.hasErrors()) {
            menuItemService.getMenuItem(kitchen.getId(), itemId);
            populateMenu(kitchen, model);
            model.addAttribute("menuItemRequest", new MenuItemRequest());
            model.addAttribute("editItemId", itemId);
            return "kitchen-menu";
        }

        menuItemService.updateMenuItem(kitchen.getId(), itemId, request);
        return "redirect:/kitchen-menu";
    }

    @PostMapping("/kitchen-menu/{itemId}/delete")
    public String deleteMenuItem(@PathVariable("itemId") UUID itemId,
                                 @AuthenticationPrincipal UserData userData,
                                 RedirectAttributes redirectAttributes) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());

        if (!menuItemService.deleteMenuItem(kitchen.getId(), itemId)) {
            redirectAttributes.addFlashAttribute(
                    "menuError",
                    "This dish can’t be deleted because it appears in an existing order."
            );
        }

        return "redirect:/kitchen-menu";
    }

    private void populateMenu(Kitchen kitchen, Model model) {
        model.addAttribute("kitchen", kitchen);
        model.addAttribute("menuItems", menuItemService.getAllMenuItems(kitchen.getId()));
    }

    @GetMapping("/kitchen-orders")
    public String orders(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("kitchen", kitchen);
        model.addAttribute("orders", orderService.getOrdersByKitchenId(kitchen.getId()));
        return "kitchen-orders";
    }

    @PostMapping("/kitchen-orders/{orderId}/status")
    public String changeOrderStatus(@PathVariable UUID orderId, @RequestParam("status") OrderStatus status,
                                    @AuthenticationPrincipal UserData userData) {
        orderService.changeOrderStatus(userData.getUserId(), orderId, status);
        return "redirect:/kitchen-orders";
    }

    @GetMapping("/kitchen-profile")
    public String reviews(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("kitchen", kitchen);
        return "kitchen-profile";
    }

    @GetMapping("/kitchen-settings")
    public String settings(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("kitchen", kitchen);
        model.addAttribute("kitchenSettingsRequest", new KitchenSettingsRequest(
                kitchen.getName(), kitchen.getDescription(), kitchen.getDeliveryTime(),
                kitchen.getDeliveryFee(), kitchen.isOpen()));
        return "kitchen-settings";
    }

    @PostMapping("/kitchen-settings")
    public String updateSettings(
            @Valid @ModelAttribute("kitchenSettingsRequest") KitchenSettingsRequest request,
            BindingResult bindingResult,
            @AuthenticationPrincipal UserData userData,
            Model model,
            RedirectAttributes redirectAttributes) {

        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("kitchen", kitchen);

        if (bindingResult.hasErrors()) {
            return "kitchen-settings";
        }

        if (kitchenService.existsKitchenName(request.getName().strip(), userData.getUserId())){
            bindingResult.rejectValue("name", "kitchen.name.duplicate", "Kitchen name already exists");
            return "kitchen-settings";
        }

        kitchenService.updateSettings(userData.getUserId(), request);
        redirectAttributes.addFlashAttribute("settingsMessage", "Kitchen settings saved.");
        return "redirect:/kitchen-settings";
    }

    @GetMapping("/kitchen-reviews")
    public String kitchenReviews(@AuthenticationPrincipal UserData userData, Model model) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        model.addAttribute("kitchen", kitchen);
        try {
            model.addAttribute("reviews", kitchenReviewService.getReviewsForKitchen(kitchen.getId()));
        } catch (FeignException exception) {
            model.addAttribute("reviewLoadError", "Could not load reviews. Try again later.");
        }
        return "kitchen-reviews";
    }

    @PostMapping("/kitchen-reviews/{reviewId}/delete")
    public String deleteKitchenReview(@PathVariable("reviewId") UUID reviewId,
                                      @AuthenticationPrincipal UserData userData,
                                      RedirectAttributes redirectAttributes) {
        Kitchen kitchen = kitchenService.getKitchenByUserId(userData.getUserId());
        try {
            kitchenReviewService.deleteReviewByKitchen(kitchen.getId(), reviewId);
            redirectAttributes.addFlashAttribute("reviewMessage", "Review deleted.");
        } catch (FeignException.NotFound exception) {
            redirectAttributes.addFlashAttribute("reviewError", "This review is no longer available.");
        } catch (FeignException exception) {
            redirectAttributes.addFlashAttribute("reviewError", "Could not delete the review. Try again later.");
        }
        return "redirect:/kitchen-reviews";
    }
}
