package org.tbk.spring.lnurl.security.ui;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;
import org.tbk.lnurl.Lnurl;
import org.tbk.lnurl.simple.SimpleLnurl;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.Base64;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LnurlQrcodeTest {

    private static final Lnurl LNURL = SimpleLnurl.fromUri(URI.create("https://example.com/lnurl-auth/wallet/login?tag=login&k1=cb5a02549b96609c99818cf587a9954da337222591df284d36db9114bd430cb3"));

    @Test
    void itShouldCreateScannableQrCode() throws Exception {
        String dataUri = LnurlQrcode.toPngDataUri(LNURL, 300).orElseThrow();
        assertThat(dataUri, startsWith("data:image/png;base64,"));

        byte[] png = Base64.getDecoder().decode(dataUri.substring("data:image/png;base64,".length()));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth(), is(300));

        String decoded = new QRCodeReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))),
                Map.of(DecodeHintType.PURE_BARCODE, Boolean.TRUE)
        ).getText();

        assertThat(decoded, is(LNURL.toLnurlString()));
    }

    @Test
    void itShouldRejectInvalidSize() {
        assertThrows(IllegalArgumentException.class, () -> LnurlQrcode.toPngDataUri(LNURL, 0));
    }
}
