package com.ruoyi.web.controller.tool;

import com.aliyun.oss.model.OSSObject;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.utils.qiniu.QiniuUtils;
import com.ruoyi.xmbj.api.service.OssService;
import com.ruoyi.xmbj.service.IAfUserSubscriptionsService;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.FileCopyUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@RestController
@RequestMapping("/api/scenes")
@CrossOrigin(origins = "*")
public class SceneController {

    private static final String SHARE_DIR = "./data/share";
    @Autowired
    private IAfUserSubscriptionsService afUserSubscriptionsService;



    /**
     * 订阅到期自动续期。原本挂在 /api/** 匿名通道上，任何人 GET 一下就能触发全站续期，
     * 属于收入侧的越权入口（且非幂等：续完一期再调继续往后延）。
     * 现已要求认证 + 限超管，正常应由定时任务触发。
     */
    @PreAuthorize("@ss.hasRole('admin')")
    @GetMapping("scheduled/executeUserPlan")
    public R<?> executeUserPlan() {
        afUserSubscriptionsService.updateProductSubscriptionsPlan();
        return R.ok();
    }

    @Autowired
    private OssService ossService;
//    private QiniuUtils qiniuUtils;
    private static final String STORAGE_DIR = "./data/scenes";

    /**
     * 单个画布（场景 / 分享）允许的最大字节数。
     * 正常 Excalidraw 场景即使内嵌截图也就几 MB，16MB 足够用；
     * 原来完全没有上限，配合 nginx 的 200m，一次匿名请求就能把 200MB 读进 768MB 的堆。
     */
    private static final long MAX_SCENE_BYTES = 16L * 1024 * 1024;

    /**
     * 场景内存缓存最多占用的字节数。
     * 原来是无界 ConcurrentHashMap，匿名用户只要不停换 roomId 写入，
     * 每个房间都会在堆里留一份完整密文，只增不减（重启才释放）。
     */
    private static final long MAX_SCENE_CACHE_BYTES = 64L * 1024 * 1024;

    private final Map<String, SceneData> sceneCache = new ConcurrentHashMap<>();
    private final AtomicLong sceneCacheBytes = new AtomicLong();

    public SceneController() {
        log.info("SceneController initialized");
        try {
            Files.createDirectories(Paths.get(STORAGE_DIR));
            log.info("Storage directory created: {}", STORAGE_DIR);
            Files.createDirectories(Paths.get(SHARE_DIR));
            log.info("Share directory created: {}", SHARE_DIR);
        } catch (IOException e) {
            log.error("Failed to create storage directories", e);
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SceneData {
        private int sceneVersion;
        private String iv;
        private String ciphertext;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaveRequest {
        private String roomId;
        private int sceneVersion;
        private String iv;
        private String ciphertext;
    }

    @GetMapping("/{roomId}")
    public ResponseEntity<?> getScene(@PathVariable String roomId) {
        try {
            SceneData data = loadScene(roomId);
            if (data != null) {
                return ResponseEntity.ok(data);
            }
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Failed to load scene: {}", roomId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping
    public ResponseEntity<?> saveScene(@RequestBody SaveRequest request) {
        try {
            // 正文已在反序列化时进堆，这里拦住是为了不把超限内容再落盘、
            // 不让它进入内存缓存（真正的前置拦截在 ScenePayloadLimitFilter）。
            if (request.getCiphertext() != null
                    && request.getCiphertext().getBytes(StandardCharsets.UTF_8).length > MAX_SCENE_BYTES)
            {
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                        .body(error("画布数据超过 " + MAX_SCENE_BYTES / 1024 / 1024 + "MB 上限"));
            }
            saveSceneToFile(request.getRoomId(), request.getSceneVersion(), request.getIv(), request.getCiphertext());
            return ResponseEntity.ok(new HashMap<String,Object>(){{put("success", true);}});
        } catch (Exception e) {
            log.error("Failed to save scene: {}", request.getRoomId(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    private SceneData loadScene(String roomId) throws IOException {
        SceneData cached = sceneCache.get(roomId);
        if (cached != null) {
            return cached;
        }

        Path filePath = getScenePath(roomId);
        if (Files.exists(filePath)) {
            // 历史遗留的超大文件不当场读进堆，直接按「不可用」处理，
            // 避免一次 GET 就把整个堆吃掉。
            if (Files.size(filePath) > MAX_SCENE_BYTES)
            {
                log.warn("场景文件超过上限，已跳过：path={}, size={}", filePath, Files.size(filePath));
                return null;
            }
            List<String> content = Files.readAllLines(filePath);
            SceneData data = parseSceneData(content);
            cachePut(roomId, data);
            return data;
        }
        return null;
    }

    private void saveSceneToFile(String roomId, int sceneVersion, String iv, String ciphertext) throws IOException {
        SceneData data = new SceneData(sceneVersion, iv, ciphertext);
        if(roomId != null) {
            cachePut(roomId, data);
            Path filePath = getScenePath(roomId);
            String content = String.format("%d\n%s\n%s", sceneVersion, iv, ciphertext);
            Files.write(filePath, content.getBytes(StandardCharsets.UTF_8));
        }

    }

    /**
     * 写缓存时按字节数记账，超过总上限就整体清空。
     * 数据本身在磁盘上，清空只影响下次读取的性能，不会丢数据。
     */
    private void cachePut(String roomId, SceneData data) {
        if (roomId == null || data == null) {
            return;
        }
        SceneData old = sceneCache.put(roomId, data);
        long delta = sceneBytes(data) - (old == null ? 0L : sceneBytes(old));
        long total = sceneCacheBytes.addAndGet(delta);
        if (total > MAX_SCENE_CACHE_BYTES) {
            sceneCache.clear();
            sceneCacheBytes.set(0L);
            log.debug("场景缓存超过 {}MB，已整体释放", MAX_SCENE_CACHE_BYTES / 1024 / 1024);
        }
    }

    private long sceneBytes(SceneData data) {
        long n = 0L;
        if (data.getIv() != null) {
            n += data.getIv().length();
        }
        if (data.getCiphertext() != null) {
            n += data.getCiphertext().length();
        }
        return n;
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> ret = new HashMap<>(2);
        ret.put("error", true);
        ret.put("message", message);
        return ret;
    }

    private Path getScenePath(String roomId) {
        String safeRoomId = roomId.replaceAll("[^a-zA-Z0-9_-]", "_");
        return Paths.get(STORAGE_DIR, safeRoomId + ".txt");
    }

    private SceneData parseSceneData(List<String> content) {
        if (content != null && content.size() >= 3) {
            return new SceneData(
                    Integer.parseInt(content.get(0)),
                    content.get(1).trim(),
                    content.get(2).trim()
            );
        }
        return null;
    }


    // ===== File upload/download for collaboration images =====

    /**
     * Upload an image file (already encrypted+compressed by client) to Aliyun.
     * Uses multipart/form-data as required by Java file upload.
     *
     * @param roomId collaboration room ID
     * @param fileId excalidraw file ID
     * @param file   multipart file containing encrypted binary data
     */
    @PostMapping(value = "/files/{roomId}/{fileId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadFile(
            @PathVariable String roomId,
            @PathVariable String fileId,
            @RequestParam("file") MultipartFile file) {
        Map<String,Object> result = new HashMap<>();
        try {
            if (file == null || file.isEmpty())
            {
                result.put("success", false);
                result.put("error", "上传内容为空");
                return ResponseEntity.badRequest().body(result);
            }
            // 匿名通道上的写入口，必须限大小：否则任何人都能拿它当免费图床，
            // 甚至用 200MB 的文件把 OSS 存储和流量费用刷起来
            if (file.getSize() > MAX_SCENE_BYTES)
            {
                result.put("success", false);
                result.put("error", "文件超过 " + MAX_SCENE_BYTES / 1024 / 1024 + "MB 上限");
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(result);
            }
            String safeRoomId = sanitizeId(roomId);
            String safeFileId = sanitizeId(fileId);
            String ossFileKey = buildFileKey(safeRoomId, safeFileId);

            log.info("Uploading file to Aliyun: roomId={}, fileId={}, size={}", safeRoomId, safeFileId, file.getSize());

            try (InputStream is = file.getInputStream()) {
                ossService.uploadFile(ossFileKey,is,file.getSize());
            }
            result.put("success", true);
            result.put( "fileId", safeFileId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to upload file to Aliyun: roomId={}, fileId={}", roomId, fileId, e);
            result.put("success", false);
            result.put("error", e.getMessage());
            return ResponseEntity.internalServerError().body(result);
        }
    }

    /**
     * Download an image file from Aliyun.
     * Returns the encrypted binary data as application/octet-stream.
     *
     * @param roomId collaboration room ID
     * @param fileId excalidraw file ID
     */
    @GetMapping("/files/{roomId}/{fileId}")
    public void downloadFile(
            @PathVariable String roomId,
            @PathVariable String fileId, HttpServletResponse response) {
        try {
            String safeRoomId = sanitizeId(roomId);
            String safeFileId = sanitizeId(fileId);
            String ossFileKey = buildFileKey(safeRoomId, safeFileId);

            if (!ossService.fileExists(ossFileKey)) {
                log.warn("File not found in Aliyun: roomId={}, fileId={}", safeRoomId, safeFileId);
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }

//            long contentLength = ossService.getFileSize(ossFileKey);

            OSSObject ossObject = ossService.downloadFile(ossFileKey);
            long contentLength = ossObject.getObjectMetadata().getContentLength();

            log.info("Downloading file: roomId={}, fileId={}, size={}", safeRoomId, safeFileId, contentLength);

            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            response.setContentLengthLong(contentLength);
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileId + "\"");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000");

            try (InputStream is = ossObject.getObjectContent()) {
                FileCopyUtils.copy(is, response.getOutputStream());
            }
        } catch (Exception e) {
            log.error("Failed to download file from Aliyun: roomId={}, fileId={}", roomId, fileId, e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 上传加密画布数据，生成分享链接 ID。
     * 前端调用方式：fetch(BACKEND_V2_POST, { method: "POST", body: payload.buffer })
     * 期望返回 JSON：{ "id": "xxx" }
     */
    @PostMapping("v2/post")
    public ResponseEntity<?> createShare(HttpServletRequest request) {
        // 先看声明的长度，能拒绝的连流都不用读
        if (request.getContentLengthLong() > MAX_SCENE_BYTES) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(error("画布数据超过 " + MAX_SCENE_BYTES / 1024 / 1024 + "MB 上限"));
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        Path filePath = getSharePath(id);
        try {
            // 原来是 IOUtils.toByteArray() 把整个请求体读进 byte[]，
            // 匿名通道 + 200MB 上限 = 单请求就可能把 768MB 的堆打满。
            // 改为边读边写、边计数，到上限立刻中止并删除半截文件。
            long size = copyLimited(request.getInputStream(), filePath, MAX_SCENE_BYTES);
            if (size == 0) {
                Files.deleteIfExists(filePath);
                Map<String, Object> ret = error("Empty payload");
                return ResponseEntity.badRequest().body(ret);
            }

            log.info("Share created: id={}, size={} bytes", id, size);

            Map<String, Object> result = new HashMap<>();
            result.put("id", id);
            return ResponseEntity.ok(result);

        } catch (PayloadTooLargeException e) {
            deleteQuietly(filePath);
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(error("画布数据超过 " + MAX_SCENE_BYTES / 1024 / 1024 + "MB 上限"));
        } catch (Exception e) {
            // 流式写入失败会留下半截文件，必须清掉，否则匿名用户可以靠反复失败堆积垃圾
            deleteQuietly(filePath);
            log.error("Failed to create share", e);
            Map<String, Object> ret = error(e.getMessage());
            return ResponseEntity.internalServerError().body(ret);
        }
    }

    /**
     * 根据 ID 下载加密画布数据。
     * 前端调用方式：fetch(BACKEND_V2_GET + id)
     * 期望返回二进制数据（application/octet-stream）
     */
    @GetMapping("v2/{id}")
    public ResponseEntity<?> getShare(@PathVariable String id) {
        try {
            String safeId = sanitizeId(id);
            Path filePath = getSharePath(safeId);

            if (!Files.exists(filePath)) {
                return ResponseEntity.notFound().build();
            }

            long size = Files.size(filePath);
            // 原来 readAllBytes 把整个文件读进堆，别人上传一个大文件后，
            // 任何人反复 GET 都能换算出成倍的内存占用
            log.info("Share downloaded: id={}, size={} bytes", safeId, size);

            InputStream in = Files.newInputStream(filePath);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(size)
                    .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000")
                    .body(new InputStreamResource(in));

        } catch (Exception e) {
            log.error("Failed to get share: {}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 流式拷贝并限制总字节数，超过 limit 抛 {@link PayloadTooLargeException}。
     */
    private long copyLimited(InputStream in, Path target, long limit) throws IOException {
        long total = 0L;
        byte[] buffer = new byte[64 * 1024];
        try (OutputStream out = Files.newOutputStream(target,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING))
        {
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > limit) {
                    throw new PayloadTooLargeException();
                }
                out.write(buffer, 0, n);
            }
        }
        return total;
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            log.warn("临时文件清理失败：{}", path);
        }
    }

    private static class PayloadTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private Path getSharePath(String id) {
        String safeId = sanitizeId(id);
        return Paths.get(SHARE_DIR, safeId + ".bin");
    }

    /**
     * Sanitize room/file IDs to prevent path traversal in Aliyun keys.
     */
    private String sanitizeId(String id) {
        return id.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    /**
     * Build the Aliyun object key for a scene file.
     *
     * @param roomId collaboration room ID
     * @param fileId excalidraw file ID
     * @return Aliyun key like "scenes/files/{roomId}/{fileId}"
     */
    private String buildFileKey(String roomId, String fileId) {
        return String.format("scenes/files/%s/%s", roomId, fileId);
    }

}