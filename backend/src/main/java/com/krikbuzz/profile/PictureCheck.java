package com.krikbuzz.profile;

import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.Iterator;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Accepts only a real JPEG or PNG of at most 20 KB and 128 x 128 pixels. The file's own claims are not trusted. */
final class PictureCheck {
    static final int MAX_BYTES = 20 * 1024;
    static final int MAX_SIDE = 128;

    static Optional<ProfileRepository.Picture> read(String base64) {
        if (base64 == null || base64.length() > MAX_BYTES * 4 / 3 + 4) return Optional.empty();
        try {
            byte[] data = Base64.getDecoder().decode(base64);
            if (data.length > MAX_BYTES) return Optional.empty();
            try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
                if (!readers.hasNext()) return Optional.empty();
                ImageReader reader = readers.next();
                try {
                    reader.setInput(in);
                    String format = reader.getFormatName().toLowerCase();
                    String type = format.equals("jpeg") ? "image/jpeg" : format.equals("png") ? "image/png" : null;
                    // Size is read from the header first, so a huge image is refused before it is unpacked.
                    if (type == null || reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE)
                        return Optional.empty();
                    reader.read(0);
                    return Optional.of(new ProfileRepository.Picture(type, data));
                } finally {
                    reader.dispose();
                }
            }
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
