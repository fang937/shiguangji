package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.mapper.SysConfigMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Baidu AI Studio PP-OCR (PP-StructureV3) 文档课表识别客户端：
 * 提交异步 OCR 任务 -> 轮询完成 -> 下载 JSONL -> 提取 HTML 表格与纯文本内容。
 */
@Slf4j
@Service
public class PpOcrClient {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final Pattern HTML_TABLE_PATTERN =
      Pattern.compile("<table\\b[^>]*>.*?</table>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private final SmartScheduleProperties properties;
  private final SysConfigMapper sysConfigMapper;
  private final HttpClient httpClient;

  public PpOcrClient(SmartScheduleProperties properties, SysConfigMapper sysConfigMapper) {
    this.properties = properties;
    this.sysConfigMapper = sysConfigMapper;
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
  }

  public OcrDocumentResult parseDocument(byte[] bytes, String originalFilename) {
    String apiKey = resolveApiKey();
    if (!StringUtils.hasText(apiKey)) {
      throw new BusinessException("PP-OCR API Key 未配置，请联系管理员在服务环境或系统配置中设置");
    }
    if (bytes == null || bytes.length == 0) {
      throw new BusinessException("上传的文件内容为空");
    }
    int maxBytes = Math.max(1, properties.getPpocr().getMaxFileSizeMb()) * 1024 * 1024;
    if (bytes.length > maxBytes) {
      throw new BusinessException("文件大小不能超过 " + properties.getPpocr().getMaxFileSizeMb() + " MB");
    }

    String safeName = sanitizeFilename(originalFilename);
    String mime = detectAndValidateMime(bytes, safeName);
    String upstreamFilename = toUpstreamAsciiFilename(mime);
    SmartScheduleProperties.PpOcr cfg = properties.getPpocr();

    try {
      String jobId =
          submitJob(cfg.getApiUrl(), apiKey, cfg.getModel(), bytes, upstreamFilename, mime);
      String jsonUrl =
          pollResultUrl(
              cfg.getApiUrl(), apiKey, jobId, cfg.getPollIntervalMillis(), cfg.getMaxWaitMillis());
      String jsonl = downloadText(jsonUrl);
      return parseJsonl(cfg.getModel(), jsonl);
    } catch (BusinessException e) {
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BusinessException("PP-OCR 识别被中断，请重试");
    } catch (Exception e) {
      log.error("PP-OCR 文档解析异常 file={}", safeName, e);
      throw new BusinessException("PP-OCR 服务调用失败：" + e.getMessage());
    }
  }

  private String resolveApiKey() {
    String envKey = properties.getPpocr().getApiKey();
    if (StringUtils.hasText(envKey)) {
      return envKey.trim();
    }
    try {
      SysConfig cfg =
          sysConfigMapper.selectOne(
              Wrappers.<SysConfig>lambdaQuery()
                  .in(SysConfig::getConfigKey, java.util.List.of("ppocr.api-key", "ppocr_api_key"))
                  .last("limit 1"));
      if (cfg != null && StringUtils.hasText(cfg.getConfigValue())) {
        return cfg.getConfigValue().trim();
      }
    } catch (Exception e) {
      log.warn("读取 sys_config ppocr.api-key 失败: {}", e.getMessage());
    }
    return null;
  }

  private String submitJob(
      String apiUrl, String apiKey, String model, byte[] fileBytes, String filename, String mime)
      throws Exception {
    String boundary = "----SgPpOcr" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    writeFormField(out, boundary, "model", model);
    writeFormField(
        out,
        boundary,
        "optionalPayload",
        "{\"useDocOrientationClassify\":true,\"useDocUnwarping\":false,"
            + "\"useChartRecognition\":false,\"useTableRecognition\":true}");
    writeFileField(out, boundary, "file", filename, mime, fileBytes);
    out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

    HttpRequest req =
        HttpRequest.newBuilder(URI.create(apiUrl))
            .timeout(Duration.ofSeconds(90))
            .header("Authorization", "bearer " + apiKey)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
            .build();
    HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (resp.statusCode() != 200) {
      log.warn("PP-OCR 提交失败 status={} body={}", resp.statusCode(), snippet(resp.body()));
      throw new BusinessException("PP-OCR 提交任务失败（HTTP " + resp.statusCode() + "）");
    }
    JsonNode root = MAPPER.readTree(resp.body());
    if (root.path("code").asInt(-1) != 0) {
      throw new BusinessException("PP-OCR 返回错误：" + root.path("msg").asText("未知错误"));
    }
    String jobId = root.path("data").path("jobId").asText("");
    if (!StringUtils.hasText(jobId)) {
      throw new BusinessException("PP-OCR 未返回有效的 jobId");
    }
    log.info("PP-OCR 任务已提交 jobId={}, model={}, file={}", jobId, model, filename);
    return jobId;
  }

  private String pollResultUrl(
      String apiUrl, String apiKey, String jobId, long pollIntervalMs, long maxWaitMs)
      throws Exception {
    long interval = Math.max(800L, pollIntervalMs);
    long deadline = System.currentTimeMillis() + Math.max(30000L, maxWaitMs);
    String url = apiUrl.replaceAll("/+$", "") + "/" + jobId;
    while (System.currentTimeMillis() < deadline) {
      Thread.sleep(interval);
      HttpRequest req =
          HttpRequest.newBuilder(URI.create(url))
              .timeout(Duration.ofSeconds(30))
              .header("Authorization", "bearer " + apiKey)
              .GET()
              .build();
      HttpResponse<String> resp =
          httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (resp.statusCode() != 200) {
        log.warn("PP-OCR 轮询异常 jobId={} status={}", jobId, resp.statusCode());
        continue;
      }
      JsonNode root = MAPPER.readTree(resp.body());
      JsonNode data = root.path("data");
      String state = data.path("state").asText("");
      if ("done".equalsIgnoreCase(state)) {
        String jsonUrl = data.path("resultUrl").path("jsonUrl").asText("");
        if (!StringUtils.hasText(jsonUrl)) {
          throw new BusinessException("PP-OCR 识别完成但未返回结果地址");
        }
        return jsonUrl;
      }
      if ("failed".equalsIgnoreCase(state)) {
        String msg = data.path("errorMsg").asText("文档识别失败");
        throw new BusinessException("PP-OCR 识别失败：" + msg);
      }
    }
    throw new BusinessException("PP-OCR 识别超时，请尝试上传更清晰的课表图片或较少页数的 PDF");
  }

  private String downloadText(String url) throws Exception {
    HttpRequest req =
        HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET().build();
    HttpResponse<String> resp =
        httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    if (resp.statusCode() != 200) {
      throw new BusinessException("下载 PP-OCR 结果失败（HTTP " + resp.statusCode() + "）");
    }
    return resp.body();
  }

  static OcrDocumentResult parseJsonl(String model, String jsonl) throws Exception {
    StringBuilder markdownBuf = new StringBuilder();
    List<String> htmlTables = new ArrayList<>();
    StringBuilder plainBuf = new StringBuilder();

    for (String rawLine : jsonl.split("\\r?\\n")) {
      String line = rawLine.trim();
      if (line.isEmpty()) continue;
      JsonNode node = MAPPER.readTree(line);
      JsonNode layouts = node.path("result").path("layoutParsingResults");
      if (!layouts.isArray()) continue;
      for (JsonNode layout : layouts) {
        String mdText = layout.path("markdown").path("text").asText("");
        if (StringUtils.hasText(mdText)) {
          if (markdownBuf.length() > 0) markdownBuf.append("\n\n");
          markdownBuf.append(mdText);
        }
        JsonNode blocks = layout.path("prunedResult").path("parsing_res_list");
        if (blocks.isArray()) {
          for (JsonNode block : blocks) {
            String label = block.path("block_label").asText("");
            String content = block.path("block_content").asText("");
            if (!StringUtils.hasText(content)) continue;
            if ("table".equalsIgnoreCase(label)
                || content.toLowerCase(Locale.ROOT).contains("<table")) {
              htmlTables.add(content);
            } else {
              if (plainBuf.length() > 0) plainBuf.append("\n");
              plainBuf.append(content.trim());
            }
          }
        }
      }
    }

    String fullMarkdown = markdownBuf.toString();
    if (htmlTables.isEmpty() && StringUtils.hasText(fullMarkdown)) {
      Matcher matcher = HTML_TABLE_PATTERN.matcher(fullMarkdown);
      while (matcher.find()) {
        htmlTables.add(matcher.group());
      }
    }
    if (plainBuf.length() == 0 && StringUtils.hasText(fullMarkdown)) {
      plainBuf.append(HTML_TABLE_PATTERN.matcher(fullMarkdown).replaceAll("\n"));
    }
    return new OcrDocumentResult(model, fullMarkdown, htmlTables, plainBuf.toString());
  }

  private static String toUpstreamAsciiFilename(String mime) {
    if ("application/pdf".equals(mime)) return "timetable.pdf";
    if ("image/png".equals(mime)) return "timetable.png";
    if ("image/webp".equals(mime)) return "timetable.webp";
    if ("image/bmp".equals(mime)) return "timetable.bmp";
    return "timetable.jpg";
  }

  private static String sanitizeFilename(String name) {
    if (!StringUtils.hasText(name)) return "timetable.pdf";
    String base = name.replace("\\", "/");
    int idx = base.lastIndexOf('/');
    if (idx >= 0) base = base.substring(idx + 1);
    return base.replaceAll("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]", "_");
  }

  private static boolean hasPdfMagicHeader(byte[] bytes) {
    int limit = Math.min(bytes.length, 1024);
    for (int i = 0; i <= limit - 4; i++) {
      if (bytes[i] == '%' && bytes[i + 1] == 'P' && bytes[i + 2] == 'D' && bytes[i + 3] == 'F') {
        return true;
      }
    }
    return false;
  }

  private static String detectAndValidateMime(byte[] bytes, String filename) {
    String lower = filename.toLowerCase(Locale.ROOT);
    boolean isPdf = hasPdfMagicHeader(bytes);
    boolean isPng =
        bytes.length >= 8
            && (bytes[0] & 0xFF) == 0x89
            && bytes[1] == 'P'
            && bytes[2] == 'N'
            && bytes[3] == 'G';
    boolean isJpg =
        bytes.length >= 3
            && (bytes[0] & 0xFF) == 0xFF
            && (bytes[1] & 0xFF) == 0xD8
            && (bytes[2] & 0xFF) == 0xFF;
    boolean isWebp =
        bytes.length >= 12
            && bytes[0] == 'R'
            && bytes[1] == 'I'
            && bytes[2] == 'F'
            && bytes[3] == 'F'
            && bytes[8] == 'W'
            && bytes[9] == 'E'
            && bytes[10] == 'B'
            && bytes[11] == 'P';
    boolean isBmp = bytes.length >= 2 && bytes[0] == 'B' && bytes[1] == 'M';

    if (isPdf) return "application/pdf";
    if (isPng) return "image/png";
    if (isJpg) return "image/jpeg";
    if (isWebp) return "image/webp";
    if (isBmp) return "image/bmp";

    if (lower.endsWith(".pdf")
        || lower.endsWith(".png")
        || lower.endsWith(".jpg")
        || lower.endsWith(".jpeg")
        || lower.endsWith(".webp")
        || lower.endsWith(".bmp")) {
      throw new BusinessException("文件内容与扩展名不匹配，请上传有效的 PDF 或课表图片");
    }
    throw new BusinessException("仅支持 PDF 文档或 PNG/JPG/WebP/BMP 课表图片");
  }

  private static void writeFormField(
      ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
    String header =
        "--"
            + boundary
            + "\r\nContent-Disposition: form-data; name=\""
            + name
            + "\"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n";
    out.write(header.getBytes(StandardCharsets.UTF_8));
    out.write(value.getBytes(StandardCharsets.UTF_8));
    out.write("\r\n".getBytes(StandardCharsets.UTF_8));
  }

  private static void writeFileField(
      ByteArrayOutputStream out,
      String boundary,
      String name,
      String filename,
      String mime,
      byte[] data)
      throws Exception {
    String header =
        "--"
            + boundary
            + "\r\nContent-Disposition: form-data; name=\""
            + name
            + "\"; filename=\""
            + filename
            + "\"\r\nContent-Type: "
            + mime
            + "\r\n\r\n";
    out.write(header.getBytes(StandardCharsets.UTF_8));
    out.write(data);
    out.write("\r\n".getBytes(StandardCharsets.UTF_8));
  }

  private static String snippet(String s) {
    if (s == null) return "";
    return s.length() > 300 ? s.substring(0, 300) : s;
  }

  public record OcrDocumentResult(
      String engine, String fullMarkdown, List<String> htmlTables, String plainText) {}
}
