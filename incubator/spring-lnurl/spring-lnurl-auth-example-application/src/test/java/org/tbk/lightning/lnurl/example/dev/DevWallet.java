package org.tbk.lightning.lnurl.example.dev;

import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.lnurl.test.SimpleLnurlWallet;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Signs an lnurl-auth challenge and calls its callback - like a wallet does. For local development only.
 *
 * <p>Usage: {@code DevWallet <lnurl> [wallet name]} - the same wallet name logs in the same user.
 */
public final class DevWallet {

    private DevWallet() {
        throw new UnsupportedOperationException();
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) {
            print("Usage: DevWallet <lnurl> [wallet name]");
            System.exit(2);
        }
        String lnurl = args[0].replaceFirst("(?i)^lightning:", "");
        String walletName = args.length > 1 ? args[1] : "dev";

        byte[] seed = MessageDigest.getInstance("SHA-256").digest(walletName.getBytes(StandardCharsets.UTF_8));
        SimpleLnurlWallet wallet = SimpleLnurlWallet.fromSeed(seed);

        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.parse(SimpleLnurl.fromBech32(lnurl)));
        print("wallet '" + walletName + "' with linking key " + signed.getLinkingKey().toHex());

        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(signed.toLnurl().toUri()).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            print(response.statusCode() + " " + response.body());
            if (response.statusCode() != 200) {
                System.exit(1);
            }
        }
    }

    // a command line tool
    // CHECKSTYLE IGNORE RegexpSinglelineJava FOR NEXT 3 LINES
    private static void print(String line) {
        System.out.println(line);
    }
}
