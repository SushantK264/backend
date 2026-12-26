package com.unitech.traceability.util;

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
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

@Component
public class QRCodeUtil {

    private static final int SAFE_QR_TEXT_LIMIT = 2400;

    public byte[] generateQRCodePng(String payload) {
        String text = payload == null ? "" : payload;
        try {
            return renderPng(text);
        } catch (WriterException ex) {
            // If payload exceeds dense QR capacity, truncate cleanly with an explicit note
            String fallback = text.length() > SAFE_QR_TEXT_LIMIT
                    ? trimOnNewline(text, SAFE_QR_TEXT_LIMIT - 60) + "\n... (Search Product # in System)"
                    : text;
            try {
                return renderPng(fallback);
            } catch (WriterException | IOException retryEx) {
                throw new RuntimeException("Failed to generate Final QR code", retryEx);
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to generate Final QR code", ex);
        }
    }

    public String generateQRCodeBase64(String payload) {
        return Base64.getEncoder().encodeToString(generateQRCodePng(payload));
    }

    private byte[] renderPng(String text) throws WriterException, IOException {
        int len = text.length();
        int size = len > 800 ? 440 : (len > 300 ? 360 : 280);
        ErrorCorrectionLevel ecc = len > 350 ? ErrorCorrectionLevel.L : ErrorCorrectionLevel.M;

        QRCodeWriter writer = new QRCodeWriter();
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ecc);
        hints.put(EncodeHintType.MARGIN, 2);

        BitMatrix bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, size, size, hints);
        BufferedImage image = MatrixToImageWriter.toBufferedImage(bitMatrix);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", out);
        return out.toByteArray();
    }

    private String trimOnNewline(String text, int maxLen) {
        if (text.length() <= maxLen) return text;
        int cut = text.lastIndexOf('\n', maxLen);
        return cut > 120 ? text.substring(0, cut) : text.substring(0, maxLen);
    }
}
