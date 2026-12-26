
package com.unitech.masterdata.util;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;

@Component
public class QRCodeUtil {

    public String generateQRCode(String qrCodeId) {
        return generateQRCode(qrCodeId, 300, 2);
    }

    public String generateQRCode(String content, int sizePx, int margin) {

        try {

            QRCodeWriter qrCodeWriter = new QRCodeWriter();

            Map<EncodeHintType, Object> hints = new HashMap<>();

            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, margin);

            BitMatrix bitMatrix = qrCodeWriter.encode(
                    content,
                    BarcodeFormat.QR_CODE,
                    sizePx,
                    sizePx,
                    hints
            );

            BufferedImage image =
                    MatrixToImageWriter.toBufferedImage(bitMatrix);

            ByteArrayOutputStream outputStream =
                    new ByteArrayOutputStream();

            ImageIO.write(image, "PNG", outputStream);

            return Base64.getEncoder()
                    .encodeToString(outputStream.toByteArray());

        } catch (WriterException | IOException e) {

            throw new RuntimeException(
                    "QR Code generation failed", e);
        }
    }
}
