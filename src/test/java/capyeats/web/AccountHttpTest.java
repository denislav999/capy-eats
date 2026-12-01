package capyeats.web;

import capyeats.address.repository.AddressRepository;
import capyeats.user.model.UserRole;
import capyeats.user.service.AdminUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AccountHttpTest extends CapyEatsHttpTest {

    @Autowired
    AddressRepository addresses;

    @Autowired
    AdminUserService adminUsers;

    @Autowired
    PasswordEncoder passwords;

    @Test
    void trimsCustomerSignupAndSignsInWithHashedPassword() throws Exception {
        mvc.perform(post("/signup").with(csrf())
                        .param("username", "  newcustomer  ")
                        .param("email", "newcustomer@example.com")
                        .param("password", "example-password"))
                .andExpect(redirectedUrl("/login"));

        var created = users.findByUsername("newcustomer").orElseThrow();
        assertThat(created.getRole()).isEqualTo(UserRole.USER);
        assertThat(created.getPassword()).isNotEqualTo("example-password");
        assertThat(passwords.matches("example-password", created.getPassword())).isTrue();

        mvc.perform(formLogin().user("newcustomer").password("example-password"))
                .andExpect(authenticated().withUsername("newcustomer"))
                .andExpect(redirectedUrl("/"));
        mvc.perform(get("/").with(user(principal(created))))
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void rejectsDuplicateSignupFieldsAndShortTrimmedUsernames() throws Exception {
        account("existing", UserRole.USER);
        mvc.perform(post("/signup").with(csrf())
                        .param("username", " existing ")
                        .param("email", "existing@example.com")
                        .param("password", "example-password"))
                .andExpect(view().name("signup"))
                .andExpect(model().attributeHasFieldErrors("registerRequest", "username", "email"));

        mvc.perform(post("/signup").with(csrf())
                        .param("username", "ivan  ")
                        .param("email", "short@example.com")
                        .param("password", "example-password"))
                .andExpect(model().attributeHasFieldErrors("registerRequest", "username"));
        assertThat(users.findByEmailIgnoreCase("short@example.com")).isEmpty();
    }

    @Test
    void registersKitchenOwnerAndRejectsAnExistingKitchenName() throws Exception {
        mvc.perform(get("/signup-kitchen")).andExpect(view().name("signup-kitchen"));
        mvc.perform(kitchenSignup(" owner123 ", "owner@example.com").with(csrf()))
                .andExpect(redirectedUrl("/login"));
        var owner = users.findByUsername("owner123").orElseThrow();
        assertThat(owner.getRole()).isEqualTo(UserRole.KITCHEN_OWNER);
        mvc.perform(get("/").with(user(principal(owner))))
                .andExpect(redirectedUrl("/kitchen-overview"));

        mvc.perform(kitchenSignup("secondowner", "second@example.com").with(csrf()))
                .andExpect(model().attributeHasFieldErrors("kitchenOwnerRequest", "kitchenName"));
        assertThat(users.findByUsername("secondowner")).isEmpty();
    }

    @Test
    void savesProfileDetailsAndRequiresReloginOnlyAfterRenaming() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var signedIn = user(principal(customer));
        mvc.perform(get("/profile").with(signedIn))
                .andExpect(view().name("profile"))
                .andExpect(model().attribute("totalReviews", 0));

        mvc.perform(post("/profile").with(signedIn).with(csrf())
                        .param("username", " customer1 ")
                        .param("email", customer.getEmail())
                        .param("fullName", "Customer One"))
                .andExpect(redirectedUrl("/profile"));
        assertThat(users.findById(customer.getId()).orElseThrow().getFullName()).isEqualTo("Customer One");

        mvc.perform(post("/profile").with(signedIn).with(csrf())
                        .param("username", " renamed123 ")
                        .param("email", customer.getEmail()))
                .andExpect(redirectedUrl("/login"));
        assertThat(users.findById(customer.getId()).orElseThrow().getUsername()).isEqualTo("renamed123");
    }

    @Test
    void showsFieldErrorsInsteadOfReplacingProfileWithSomeoneElsesUsername() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var other = account("customer2", UserRole.USER);
        mvc.perform(post("/profile").with(user(principal(customer))).with(csrf())
                        .param("username", other.getUsername())
                        .param("email", other.getEmail()))
                .andExpect(view().name("profile"))
                .andExpect(model().attributeHasFieldErrors("profileUpdateRequest", "username", "email"))
                .andExpect(model().attribute("profileEditing", true));
        assertThat(users.findById(customer.getId()).orElseThrow().getUsername()).isEqualTo("customer1");
    }

    @Test
    void createsEditsAndDeletesAnOwnedAddress() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var signedIn = user(principal(customer));
        mvc.perform(get("/profile/addresses").with(signedIn)).andExpect(view().name("addresses"));
        mvc.perform(addressForm("/profile/addresses", "Home", "1000").with(signedIn).with(csrf()))
                .andExpect(redirectedUrl("/profile/addresses"));
        var stored = addresses.findAllByUser_IdOrderByLabelAsc(customer.getId()).get(0);
        String path = "/profile/addresses/" + stored.getId();
        mvc.perform(get(path + "/edit").with(signedIn))
                .andExpect(model().attribute("editAddressId", stored.getId()));
        mvc.perform(addressForm(path, "Work", "invalid").with(signedIn).with(csrf()))
                .andExpect(model().attributeHasFieldErrors("addressRequest", "postalCode"));
        mvc.perform(addressForm(path, "Work", "1000").with(signedIn).with(csrf()))
                .andExpect(redirectedUrl("/profile/addresses"));
        assertThat(addresses.findById(stored.getId()).orElseThrow().getLabel()).isEqualTo("Work");
        mvc.perform(post(path + "/delete").with(signedIn).with(csrf()))
                .andExpect(redirectedUrl("/profile/addresses"));
        assertThat(addresses.existsById(stored.getId())).isFalse();
    }

    @Test
    void invalidAndMissingAddressesHaveUsefulErrors() throws Exception {
        var customer = account("customer1", UserRole.USER);
        var signedIn = user(principal(customer));
        mvc.perform(addressForm("/profile/addresses", "Home", "bad").with(signedIn).with(csrf()))
                .andExpect(view().name("addresses"))
                .andExpect(model().attributeHasFieldErrors("addressRequest", "postalCode"));
        assertThat(addresses.findAllByUser_IdOrderByLabelAsc(customer.getId())).isEmpty();

        mvc.perform(get("/profile/addresses/{id}/edit", UUID.randomUUID()).with(signedIn)
                        .accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Address not found")));
    }

    @Test
    void enforcesAdminAndCsrfBeforeChangingRoles() throws Exception {
        var admin = account("testadmin", UserRole.ADMIN);
        var customer = account("customer1", UserRole.USER);
        String rolePath = "/admin/users/" + customer.getId() + "/role";
        mvc.perform(get("/admin/users").with(user(principal(customer))))
                .andExpect(status().isForbidden());
        mvc.perform(post(rolePath).with(user(principal(admin))).param("role", "ADMIN"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(user(principal(admin))))
                .andExpect(view().name("admin-users"))
                .andExpect(content().string(containsString(customer.getUsername())));
        mvc.perform(post(rolePath).with(user(principal(admin))).with(csrf()).param("role", "ADMIN"))
                .andExpect(redirectedUrl("/admin/users"));
        assertThat(users.findById(customer.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
        mvc.perform(post(rolePath).with(user(principal(admin))).with(csrf()).param("role", "USER"))
                .andExpect(redirectedUrl("/admin/users"));
        assertThat(users.findById(customer.getId()).orElseThrow().getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void protectsKitchenOwnersAndExistingAdminsDuringRoleManagement() throws Exception {
        var customer = account("customer1", UserRole.USER);
        adminUsers.bootstrapAdmin(customer.getUsername());
        assertThat(users.findById(customer.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
        var owner = account("testowner", UserRole.KITCHEN_OWNER);
        var admin = user(principal(customer));
        mvc.perform(post("/admin/users/{id}/role", owner.getId()).with(admin).with(csrf())
                        .param("role", "USER").accept(MediaType.TEXT_HTML))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/admin/users/{id}/role", customer.getId()).with(admin).with(csrf())
                        .param("role", "USER").accept(MediaType.TEXT_HTML))
                .andExpect(status().isBadRequest());
        assertThat(users.findById(owner.getId()).orElseThrow().getRole()).isEqualTo(UserRole.KITCHEN_OWNER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"about", "press", "careers", "resources", "partner", "support", "privacy", "terms", "cookies"})
    void publicInformationPageIsAvailableWithoutAnAccount(String page) throws Exception {
        mvc.perform(get("/" + page)).andExpect(status().isOk()).andExpect(view().name(page));
    }

    private MockHttpServletRequestBuilder kitchenSignup(String username, String email) {
        return post("/signup-kitchen").param("username", username)
                .param("email", email).param("kitchenName", "Demo Kitchen").param("password", "example-password");
    }

    private MockHttpServletRequestBuilder addressForm(String path, String label, String postalCode) {
        return post(path).param("label", label).param("addressType", "HOME")
                .param("city", "Sofia").param("postalCode", postalCode)
                .param("street", "Vitosha").param("streetNumber", "12");
    }
}
