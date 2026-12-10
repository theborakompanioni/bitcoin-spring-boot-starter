package org.tbk.spring.lnurl.security.ui;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.FastByteArrayOutputStream;
import org.tbk.lnurl.Lnurl;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import static com.google.common.base.Preconditions.checkArgument;

@Slf4j
final class LnurlQrcode {
    private static final Map<EncodeHintType, ?> HINTS = Map.of(
            EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN, 0
    );

    private LnurlQrcode() {
        throw new UnsupportedOperationException();
    }

    /**
     * Creates a QR code of the given lnurl as png image.
     *
     * @return the image as data uri, e.g. "data:image/png;base64,...", or empty if it could not be created
     */
    static Optional<String> toPngDataUri(Lnurl lnurl, int size) {
        checkArgument(size > 0, "'size' must be a positive integer");
        try {
            return Optional.of("data:image/png;base64," + Base64.getEncoder().encodeToString(toPng(lnurl, size)));
        } catch (IOException | WriterException e) {
            log.warn("Could not create lnurl-auth qr code - page will only display the lnurl as text: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static byte[] toPng(Lnurl lnurl, int size) throws IOException, WriterException {
        var matrix = new QRCodeWriter().encode(lnurl.toLnurlString(), BarcodeFormat.QR_CODE, size, size, HINTS);
        try (FastByteArrayOutputStream os = new FastByteArrayOutputStream(1_024)) {
            MatrixToImageWriter.writeToStream(matrix, "png", os);
            return os.toByteArray();
        }
    }
}
