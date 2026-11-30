package gn.projet.cotisation.controller;

import gn.projet.cotisation.entity.Role;
import gn.projet.cotisation.entity.Utilisateur;
import gn.projet.cotisation.security.CustomUserDetails;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Preuve de bout en bout des règles d'autorisation ajoutées à SecurityConfig pour /api/utilisateurs.
 * Avant ce correctif : POST /api/utilisateurs était "permitAll" (n'importe qui, non authentifié,
 * pouvait créer un compte avec le rôle de son choix, y compris ADMIN), et GET /api/utilisateurs
 * (l'annuaire complet) n'exigeait qu'une authentification, sans restriction de rôle.
 *
 * @Transactional comme BaseEntityAuditingTest/ValidationIntegrationTest, même si aucun de ces tests
 * n'écrit en base (les refus 401/403 sont stoppés par le filtre de sécurité avant d'atteindre le
 * contrôleur) : garde-fou si l'un d'eux venait à changer.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Transactional
class UtilisateurSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String CORPS_CREATION_VALIDE = """
            {"nom":"Test","prenom":"Test","telephone":"620000000","motDePasse":null,"roleIds":[],"villageId":null,"villagesGeresIds":[]}
            """;

    @Test
    void creer_sansAuthentification_estRefuse() throws Exception {
        // Avant le correctif, cette même requête aurait réussi (200) : POST /api/utilisateurs était public.
        mockMvc.perform(post("/api/utilisateurs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CORPS_CREATION_VALIDE))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "MEMBRE")
    void creer_avecRoleMembre_estRefuse() throws Exception {
        mockMvc.perform(post("/api/utilisateurs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CORPS_CREATION_VALIDE))
                .andExpect(status().isForbidden());
    }

    @Test
    void listerTousLesUtilisateurs_sansAuthentification_estRefuse() throws Exception {
        mockMvc.perform(get("/api/utilisateurs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "PRESIDENT")
    void listerTousLesUtilisateurs_avecRolePresident_estRefuse() throws Exception {
        // Avant le correctif, n'importe quel utilisateur authentifié (y compris un simple président ou
        // membre) pouvait réclamer l'annuaire complet (noms/téléphones/rôles/villages de tout le monde).
        mockMvc.perform(get("/api/utilisateurs"))
                .andExpect(status().isForbidden());
    }

    @Test
    void monProfil_avecUtilisateurAuthentifie_renvoieSonPropreProfilSansToucherLaBase() throws Exception {
        Role roleMembre = new Role();
        roleMembre.setId(1L);
        roleMembre.setNom("MEMBRE");

        Utilisateur connecte = new Utilisateur();
        connecte.setId(42L);
        connecte.setNom("Barry");
        connecte.setPrenom("Mamadou");
        connecte.setTelephone("620000001");
        connecte.setRoles(new HashSet<>(Set.of(roleMembre)));

        CustomUserDetails principal = new CustomUserDetails(connecte);
        var authentication = new UsernamePasswordAuthenticationToken(
                principal, null, Set.of(new SimpleGrantedAuthority("ROLE_MEMBRE"))
        );

        // GET /api/utilisateurs/moi mappe directement le principal (voir UtilisateurController.monProfil) :
        // aucun accès base de données, donc vérifiable même sans connexion MySQL disponible ici.
        mockMvc.perform(get("/api/utilisateurs/moi")
                        .with(SecurityMockMvcRequestPostProcessors.authentication(authentication)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.nom").value("Barry"))
                .andExpect(jsonPath("$.telephone").value("620000001"));
    }
}
