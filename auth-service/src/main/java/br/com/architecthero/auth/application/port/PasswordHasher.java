package br.com.architecthero.auth.application.port;

/**
 * Porta de saída para criptografar e validar senhas (implementada com BCrypt na infraestrutura).
 */
public interface PasswordHasher {

    String hash(String rawPassword);

    boolean matches(String rawPassword, String hashedPassword);
}
