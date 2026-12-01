package com.mediamesh.streamingservice.service;

import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

@Component
public class HlsManifestRewriter {

    public String rewriteMasterPlaylist(String masterM3u8, UUID mediaId, String playbackToken){

        // todo
    }

    public String rewriteMediaPlaylist(String mediaM3u8, String baseS3Prefix, Function<String, String> urlSigner){

        // todo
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
        // todo
    }
}
