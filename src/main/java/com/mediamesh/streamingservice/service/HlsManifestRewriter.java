package com.mediamesh.streamingservice.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Component
public class HlsManifestRewriter {

    private static final Pattern URI_ATTR_PATTERN = Pattern.compile("URI=\"([^\"]+)\"");
    private static final long MIN_PRESIGN_TTL_SECONDS = Duration.ofHours(2).toSeconds();
    private static final long MAX_PRESIGN_TTL_SECONDS = Duration.ofHours(12).toSeconds();

    public String rewriteMasterPlaylist(String masterM3u8, UUID mediaId, String playbackToken){

        String[] lines = masterM3u8.split("\\R");
        StringBuilder sb = new StringBuilder();

        for (String line : lines){
            String trimmed = line.trim();

            if (trimmed.isEmpty()){
                sb.append(line)
                        .append("\n");
                continue;
            }

            if (trimmed.startsWith("#EXT-X-MEDIA:") || trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF:")) {
                line = rewriteUriAttribute(line, uri -> buildStreamUrl(mediaId, uri, playbackToken));
                sb.append(line)
                        .append("\n");
                continue;
            }

            if (trimmed.startsWith("#")){
                sb.append(line)
                        .append("\n");
                continue;
            }

            line = buildStreamUrl(mediaId, trimmed, playbackToken);
            sb.append(line)
                    .append("\n");
        }

        return sb.toString();
    }

    public String rewriteMediaPlaylist(String mediaM3u8, String baseS3Prefix, Function<String, String> urlSigner){

        String prefix = baseS3Prefix.endsWith("/") ? baseS3Prefix : baseS3Prefix + "/";

        String[] lines = mediaM3u8.split("\\R");
        StringBuilder sb = new StringBuilder();

        for (String line : lines){
            String trimmed = line.trim();

            if (trimmed.isEmpty()){
                sb.append(line)
                        .append("\n");
                continue;
            }

            if (trimmed.startsWith("#EXT-X-MAP:") || trimmed.startsWith("#EXT-X-KEY:")){
                line = rewriteUriAttribute(line, uri -> {
                    validateRelativePath(uri);
                    return urlSigner.apply(prefix + uri);
                });
                sb.append(line)
                        .append("\n");
                continue;
            }

            if (trimmed.startsWith("#")){
                sb.append(line)
                        .append("\n");
                continue;
            }

            validateRelativePath(trimmed);

            line = urlSigner.apply(prefix + trimmed);
            sb.append(line)
                    .append("\n");
        }

        return sb.toString();
    }

    public Duration computePresignTtl(long durationSec) {
        long targetSeconds = (long) Math.ceil(Math.max(0L, durationSec) * 1.5);
        long clampedSeconds = Math.clamp(targetSeconds, MIN_PRESIGN_TTL_SECONDS, MAX_PRESIGN_TTL_SECONDS);
        return Duration.ofSeconds(clampedSeconds);
    }



    private void validateRelativePath(String path) {

        if (path == null || path.isBlank() || path.startsWith("/")
                || Stream.of("://", "..", "\\").anyMatch(path::contains)) {

            throw new IllegalArgumentException("Invalid relative path: " + path);
        }

    }

    private String buildStreamUrl(UUID mediaId, String relativePath, String playbackToken){

        validateRelativePath(relativePath);

        StringBuilder urlBuilder = new StringBuilder();

        urlBuilder.append("/api/v1/stream/" )
        .append(mediaId.toString()).append("/")
        .append(relativePath);

        if (playbackToken != null && !playbackToken.isBlank()) {
            urlBuilder.append("?pt=").append(playbackToken);
        }

        return urlBuilder.toString();
    }

    private String rewriteUriAttribute(String line, UnaryOperator<String> replacement){

        Matcher uriAttrMatcher = URI_ATTR_PATTERN.matcher(line);
        StringBuilder sb = new StringBuilder();
        while (uriAttrMatcher.find()) {
            String originalUri = uriAttrMatcher.group(1);
            String rewrittenUri = replacement.apply(originalUri);
            uriAttrMatcher.appendReplacement(sb, "URI=\"" + Matcher.quoteReplacement(rewrittenUri) + "\"");
        }
        uriAttrMatcher.appendTail(sb);
        return sb.toString();
    }
}
