package dev.vexx.client.visual;

/** A four-cornered face with a colour per corner, so light can fade smoothly across it. v is four {x, y, z} points. */
public record SoftQuad(double[][] v, int[] argb) {}
