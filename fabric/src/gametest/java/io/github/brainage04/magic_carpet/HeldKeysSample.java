package io.github.brainage04.magic_carpet;

/** A carpet's velocity at one tick, in blocks per tick, stamped with the server tick. */
record HeldKeysSample(long gameTime, double horizontal, double vertical) {}
