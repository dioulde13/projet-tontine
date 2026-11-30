package gn.projet.cotisation.exception.utilisateur;

// Levée quand un PRESIDENT tente de modifier/supprimer un utilisateur qui n'est pas un membre
// d'un village qu'il gère (voir UtilisateurServiceImpl.verifierPresidentGereCeMembre). Un ADMIN
// n'est jamais concerné par cette vérification.
public class UtilisateurNonGereException extends RuntimeException {

    public UtilisateurNonGereException() {
        super("Vous ne gérez pas cet utilisateur");
    }
}
