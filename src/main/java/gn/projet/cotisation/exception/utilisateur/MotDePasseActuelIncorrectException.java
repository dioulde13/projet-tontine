package gn.projet.cotisation.exception.utilisateur;

public class MotDePasseActuelIncorrectException extends RuntimeException {

    public MotDePasseActuelIncorrectException() {
        super("Le mot de passe actuel est incorrect");
    }
}
