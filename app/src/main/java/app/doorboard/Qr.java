package app.doorboard;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

final class Qr {
    private Qr() {}

    /** One entry per QR module, true = dark. Null if the text can't be encoded. */
    static boolean[][] encode(String text) {
        if (text == null || text.length() == 0) return null;
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.MARGIN, 0);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        try {
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1, hints);
            int w = m.getWidth();
            int h = m.getHeight();
            boolean[][] out = new boolean[h][w];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) out[y][x] = m.get(x, y);
            }
            return out;
        } catch (WriterException e) {
            return null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
