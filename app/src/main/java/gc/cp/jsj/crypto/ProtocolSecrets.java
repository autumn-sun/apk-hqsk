package gc.cp.jsj.crypto;

/** Wire-protocol constants shared with quick-app-base, kept separate from environment routing. */
public final class ProtocolSecrets {
    private ProtocolSecrets() {}

    public static String authorizationSuffix() {
        return "1IlX5tknZDZsg8xUyyiA1pOdpsexz0Rq";
    }

    public static byte[] aesKey() {
        return join(new String[]{"nLrbOJLw", "ECI7m\\zT"}).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public static String alphabet() {
        return join(new String[]{":pRB[YDN", "PryauwVND6lm", "M6NoyI|30", "hVv9<m:]u;I", "gy6NMjlTZs", "8\\sgiYln]~VM!", "K"});
    }

    private static String join(String[] parts) {
        StringBuilder decoded = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            for (char c : parts[i].toCharArray()) {
                decoded.append((char) ((c - 32 - (i + 1) + 95) % 95 + 32));
            }
        }
        return decoded.toString();
    }
}
