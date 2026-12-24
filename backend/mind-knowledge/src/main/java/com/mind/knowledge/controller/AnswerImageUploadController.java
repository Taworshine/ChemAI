package com.mind.knowledge.controller;

import com.mind.common.Result;
import com.mind.system.entity.SysUser;
import com.mind.system.service.SubjectContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

/** 教师参考答案图片：保存到本系统部署目录，通过同源 URL 给学生端展示。 */
@RestController
@RequestMapping("/api/uploads")
public class AnswerImageUploadController {

    private static final long MAX_SIZE = 8L * 1024 * 1024;
    private final SubjectContext subjectContext;
    private final Path uploadRoot;

    public AnswerImageUploadController(SubjectContext subjectContext,
                                       @Value("${app.upload-dir:./uploads}") String uploadDir) {
        this.subjectContext = subjectContext;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostMapping("/answer-image")
    public Result<Map<String, String>> upload(@RequestPart("file") MultipartFile file) {
        SysUser user = subjectContext.current();
        if (user == null || !"TEACHER".equals(user.getRole())) throw new SecurityException("仅教师可上传答案图片");
        if (file.isEmpty()) throw new IllegalArgumentException("请选择答案图片");
        if (file.getSize() > MAX_SIZE) throw new IllegalArgumentException("答案图片不能超过 8 MB");
        try {
            byte[] bytes = file.getBytes();
            String extension = imageExtension(bytes);
            String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
            Path directory = uploadRoot.resolve(Paths.get("answer-images", datePath.split("/"))).normalize();
            if (!directory.startsWith(uploadRoot)) throw new SecurityException("上传目录不正确");
            Files.createDirectories(directory);
            String storedName = UUID.randomUUID() + extension;
            Path target = directory.resolve(storedName).normalize();
            Files.write(target, bytes);
            return Result.ok(Map.of("url", "/uploads/answer-images/" + datePath + "/" + storedName));
        } catch (IOException e) {
            throw new IllegalStateException("答案图片保存失败，请检查服务器上传目录权限");
        }
    }

    /** 按文件头识别格式，不依赖可伪造的扩展名或 Content-Type。 */
    private String imageExtension(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xff) == 0x89 && b[1] == 0x50 && b[2] == 0x4e && b[3] == 0x47
                && b[4] == 0x0d && b[5] == 0x0a && b[6] == 0x1a && b[7] == 0x0a) return ".png";
        if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) return ".jpg";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return ".webp";
        throw new IllegalArgumentException("仅支持 JPEG、PNG、WebP 图片");
    }
}
