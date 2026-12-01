package com.mediamesh.streamingservice.service;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

@Service
@Slf4j
@RequiredArgsConstructor
public class HlsStorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StringRedisTemplate stringRedisTemplate;
    private static final String PLAYLIST_CACHE_PREFIX = "streaming:playlist:";

    @Value("${hls.ttl:6h}")
    private Duration playlistCacheTTL;

    public String getUnsignedPlaylist(String bucket, String s3key){

        String playlistKey = PLAYLIST_CACHE_PREFIX + bucket + ":" + s3key;
        String cachedPlaylist = null;
        try {
            cachedPlaylist = stringRedisTemplate.opsForValue().get(playlistKey);
        } catch (DataAccessException e) {
            log.error("Could not get playlist from redis - {}", e.getMessage());
        }

        if(cachedPlaylist != null){
            log.info("Cached playlist found for bucket {} and key {}", bucket, s3key);
            return cachedPlaylist;
        }

        String fetchedPlaylist = null;

        try {

            fetchedPlaylist = s3Client.getObjectAsBytes(GetObjectRequest
                    .builder()
                    .bucket(bucket)
                    .key(s3key)
                    .build()
            ).asUtf8String();

        } catch (NoSuchKeyException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Playlist not found");
        }


        try {

            stringRedisTemplate.opsForValue().set(playlistKey, fetchedPlaylist,playlistCacheTTL);
            log.info("Fetched key {} and cached for {}", s3key, playlistCacheTTL.toString());

        } catch (DataAccessException e) {
            log.warn("Failed to set playlist in cache: {}" , e.getMessage());
        }


        return fetchedPlaylist;

    }

    public String presignGetUrl(String bucket, String s3key, Duration duration){
        GetObjectRequest getObjectRequest = GetObjectRequest
                .builder()
                .bucket(bucket)
                .key(s3key)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest
                .builder()
                .signatureDuration(duration)
                .getObjectRequest(getObjectRequest)
                .build();

        return s3Presigner.presignGetObject(presignRequest)
                .url()
                .toString();

    }

    public void evictPlaylist(String bucket, String s3key){
        try {
            stringRedisTemplate.delete(PLAYLIST_CACHE_PREFIX + bucket + ":" + s3key);
        } catch (DataAccessException e) {
            log.error("Could not delete playlist from redis - {}", e.getMessage());
        }

    }

}
