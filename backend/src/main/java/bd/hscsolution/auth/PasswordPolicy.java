package bd.hscsolution.auth;

import java.util.regex.Pattern;

public final class PasswordPolicy {
    private static final Pattern STRONG = Pattern.compile("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,200}$");
    private PasswordPolicy() {}
    public static boolean valid(String password) { return password != null && STRONG.matcher(password).matches(); }
}
