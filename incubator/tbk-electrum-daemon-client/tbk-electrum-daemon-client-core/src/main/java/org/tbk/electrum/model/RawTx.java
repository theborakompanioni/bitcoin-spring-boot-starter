package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.util.Base64;
import java.util.HexFormat;

@Value
@Builder
public class RawTx {
    private static final byte[] PSBT_MAGIC_BYTES = {'p', 's', 'b', 't', (byte) 0xff};
    private static final String PSBT_BASE64_PREFIX = Base64.getEncoder().encodeToString(PSBT_MAGIC_BYTES).replace("=", "");

    /**
     * Electrum returns transactions as hex (finalized) or as base64 encoded psbt (not finalized).
     */
    public static RawTx fromHexOrBase64(String hexOrBase64) {
        boolean psbt = hexOrBase64.startsWith(PSBT_BASE64_PREFIX);
        return RawTx.builder()
                .hex(HexFormat.of().formatHex(psbt ? Base64.getDecoder().decode(hexOrBase64) : decode(hexOrBase64)))
                .signed(!psbt)
                .build();
    }

    private static byte[] decode(String hexOrBase64) {
        try {
            return HexFormat.of().parseHex(hexOrBase64);
        } catch (IllegalArgumentException e) {
            return Base64.getDecoder().decode(hexOrBase64);
        }
    }

    @NonNull
    String hex;

    boolean signed;

    public boolean isUnsigned() {
        return !signed;
    }
}
