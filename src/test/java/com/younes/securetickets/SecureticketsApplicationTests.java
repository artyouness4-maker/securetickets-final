package com.younes.securetickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.younes.securetickets.audit.AuditLogRepository;
import com.younes.securetickets.user.CurrentUser;
import com.younes.securetickets.user.Role;
import com.younes.securetickets.user.UserRepository;
import com.younes.securetickets.user.UserService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Chaque test joue un attaquant ou verifie une regle d'acces. */
@SpringBootTest(properties = {"app.admin.email=", "app.admin.password="})
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SecureticketsApplicationTests {

    private static final String PASSWORD = "mot-de-passe-de-test";

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired UserRepository users;
    @Autowired AuditLogRepository logs;

    CurrentUser alice;
    CurrentUser bob;
    CurrentUser agent;
    CurrentUser admin;

    @BeforeEach
    void createUsers() {
        alice = newUser(Role.USER);
        bob = newUser(Role.USER);
        agent = newUser(Role.AGENT);
        admin = newUser(Role.ADMIN);
    }

    // --- Isolation des tickets (IDOR) ---

    @Test
    @DisplayName("Alice lit son ticket, Bob recoit 404 et la tentative est tracee")
    void ticketIsIsolated() throws Exception {
        String id = createTicket(alice);

        mvc.perform(get("/api/tickets/" + id).with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner").value(alice.email()));
        mvc.perform(get("/api/tickets/" + id).with(user(bob))).andExpect(status().isNotFound());

        assertThat(logs.findTop100ByOrderByIdDesc()).anyMatch(log ->
                log.getAction().equals("TICKET_ACCESS_DENIED")
                        && log.getActor().equals(bob.email())
                        && log.getTarget().equals(id));
    }

    @Test
    @DisplayName("Bob ne peut ni lire les commentaires, ni commenter, ni fermer le ticket d'Alice")
    void everyTicketOperationIsIsolated() throws Exception {
        String url = "/api/tickets/" + createTicket(alice);

        mvc.perform(get(url + "/comments").with(user(bob))).andExpect(status().isNotFound());
        mvc.perform(post(url + "/comments").with(user(bob)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"coucou\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(url + "/close").with(user(bob)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get(url).with(user(alice))).andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    @DisplayName("La liste de Bob ne contient pas le ticket d'Alice")
    void listIsIsolated() throws Exception {
        createTicket(alice);
        mvc.perform(get("/api/tickets").with(user(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/tickets").with(user(alice))).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    @DisplayName("Les notes internes sont invisibles pour le proprietaire")
    void internalNotesAreHidden() throws Exception {
        String url = "/api/tickets/" + createTicket(alice) + "/comments";
        String note = "{\"body\":\"client suspect\",\"internal\":true}";

        mvc.perform(post(url).with(user(agent)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(note)).andExpect(status().isCreated());
        mvc.perform(get(url).with(user(agent))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(url).with(user(alice))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post(url).with(user(alice)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(note)).andExpect(status().isForbidden());
    }

    // --- Roles ---

    @Test
    @DisplayName("Seule l'equipe change le statut d'un ticket")
    void onlyStaffChangesStatus() throws Exception {
        String url = "/api/tickets/" + createTicket(alice) + "/status";
        String body = "{\"status\":\"IN_PROGRESS\"}";

        mvc.perform(patch(url).with(user(alice)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(patch(url).with(user(agent)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("L'administration : 401 sans compte, 403 pour USER et AGENT, 200 pour ADMIN")
    void adminAreaIsProtected() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(user(agent))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(user(admin))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Ajouter role=ADMIN a l'inscription ne donne aucun droit")
    void cannotRegisterAsAdmin() throws Exception {
        String email = randomEmail();
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"role\":\"ADMIN\"}".formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("Changer un role ferme les sessions ouvertes de l'utilisateur")
    void roleChangeRevokesSessions() throws Exception {
        MockHttpSession session = login(agent.email());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());

        mvc.perform(patch("/api/admin/users/" + agent.id() + "/role").with(user(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    // --- Authentification ---

    @Test
    @DisplayName("Sans connexion, l'API repond 401")
    void anonymousIsRejected() throws Exception {
        mvc.perform(get("/api/tickets")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Sans jeton CSRF, une ecriture est refusee")
    void csrfTokenIsRequired() throws Exception {
        mvc.perform(post("/api/tickets").with(user(alice)).contentType(MediaType.APPLICATION_JSON)
                .content(ticketJson())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Apres 5 echecs, meme le bon mot de passe est bloque (429)")
    void bruteForceIsThrottled() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").with(csrf())
                    .param("username", alice.email()).param("password", "faux"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").with(csrf())
                .param("username", alice.email()).param("password", PASSWORD))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("Le mot de passe est stocke hache")
    void passwordIsHashed() {
        String stored = users.findByEmail(alice.email()).orElseThrow().getPasswordHash();
        assertThat(stored).startsWith("$2").doesNotContain(PASSWORD);
    }

    // --- Outils ---

    private CurrentUser newUser(Role role) {
        return CurrentUser.of(userService.create(randomEmail(), PASSWORD, role));
    }

    private static String randomEmail() {
        return UUID.randomUUID() + "@test.fr";
    }

    private static String ticketJson() {
        return "{\"title\":\"Imprimante\",\"description\":\"Elle ne marche plus\",\"priority\":\"LOW\"}";
    }

    private String createTicket(CurrentUser owner) throws Exception {
        String json = mvc.perform(post("/api/tickets").with(user(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(ticketJson()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                .param("username", email).param("password", PASSWORD))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession();
    }
}
