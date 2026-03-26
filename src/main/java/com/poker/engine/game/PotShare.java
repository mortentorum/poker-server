package com.poker.engine.game;

import java.util.Set;

/**
 * One pot (or side-pot) that can be won at showdown.
 *
 * @param amount            total chips in this pot
 * @param eligiblePlayerIds IDs of players who contributed to this pot and are
 *                          therefore eligible to win it
 */
public record PotShare(int amount, Set<String> eligiblePlayerIds) {}
