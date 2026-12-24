package com.gk.study.utils;

import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.Iterator;

/**
 * 图片上传工具：只允许常见图片格式，使用随机文件名，避免路径穿越与可执行文件上传。
 */
public final class FileUploadUtils {

    private static final Set<String> ALLOWED_EXTENSIONS =
            new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "bmp"));
    private static final long MAX_IMAGE_SIZE = 10 * 1024 * 1024L;

    private FileUploadUtils() {
    }

    public static String saveImage(MultipartFile file, String uploadPath, String folder) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new IOException("图片大小不能超过10MB");
        }
        String original = file.getOriginalFilename();
        if (!StringUtils.hasText(original) || original.lastIndexOf('.') <= 0) {
            throw new IOException("图片文件名不合法");
        }
        String ext = original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IOException("仅支持 jpg/jpeg/png/gif/webp/bmp 图片");
        }
        String contentType = file.getContentType();
        if (StringUtils.hasText(contentType) && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new IOException("仅支持上传图片文件");
        }

        String newFileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        File destDir = new File(uploadPath, folder);
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw new IOException("上传目录创建失败");
        }
        if (!"gif".equals(ext) && !"webp".equals(ext) && convertToWebp(file, destDir, newFileName)) {
            return newFileName.substring(0, newFileName.lastIndexOf('.')) + ".webp";
        }

        File destFile = new File(destDir, newFileName);
        file.transferTo(destFile);
        return newFileName;
    }

    private static boolean convertToWebp(MultipartFile file, File destDir, String newFileName) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByMIMEType("image/webp");
        if (!writers.hasNext()) {
            return false;
        }
        String fileName = newFileName.substring(0, newFileName.lastIndexOf('.')) + ".webp";
        File output = new File(destDir, fileName);
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(new FileOutputStream(output))) {
            BufferedImage image = ImageIO.read(file.getInputStream());
            if (image == null) {
                return false;
            }
            ImageWriter writer = writers.next();
            writer.setOutput(imageOutput);
            writer.write(null, new IIOImage(image, null, null), writer.getDefaultWriteParam());
            writer.dispose();
            return true;
        } catch (Exception e) {
            output.delete();
            return false;
        }
    }
}
