package com.example.weatheralert.region.service;

/**
 * 기상청 동네예보 격자 좌표 (5km x 5km).
 *
 * @param nx X 좌표 (1 ~ 149)
 * @param ny Y 좌표 (1 ~ 253)
 */
public record GridPoint(int nx, int ny) {
}
