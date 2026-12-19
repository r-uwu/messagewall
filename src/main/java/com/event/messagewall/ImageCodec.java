package com.event.messagewall;

import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.awt.image.BufferedImage;

final class ImageCodec {
    private ImageCodec() {}
    static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > 3 * 1024 * 1024) throw new IllegalArgumentException("이미지는 3MB 이하만 가능합니다.");
        try (var in = ImageIO.createImageInputStream(file.getInputStream())) {
            if (in == null) throw new IllegalArgumentException("이미지를 읽을 수 없습니다.");
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IllegalArgumentException("JPG 또는 PNG만 가능합니다.");
            var reader = readers.next();
            try {
                var format = reader.getFormatName();
                if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG"))
                    throw new IllegalArgumentException("JPG 또는 PNG만 가능합니다.");
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > 4096 || h > 4096 || (long)w*h > 8_000_000)
                    throw new IllegalArgumentException("이미지 크기는 최대 4096px, 800만 픽셀입니다.");
                BufferedImage raw = reader.read(0);
                double scale = Math.min(1.0, 1600.0 / Math.max(w,h));
                BufferedImage clean = new BufferedImage(Math.max(1,(int)(w*scale)), Math.max(1,(int)(h*scale)), BufferedImage.TYPE_INT_ARGB);
                var g=clean.createGraphics();
                try { g.drawImage(raw,0,0,clean.getWidth(),clean.getHeight(),null); } finally { g.dispose(); }
                var out=new ByteArrayOutputStream();
                ImageIO.write(clean,"png",out);
                if(out.size()> 10*1024*1024) throw new IllegalArgumentException("변환된 이미지가 너무 큽니다.");
                return out.toByteArray();
            } finally { reader.dispose(); }
        } catch (IOException e) { throw new IllegalArgumentException("이미지 파일을 읽을 수 없습니다."); }
    }
}
