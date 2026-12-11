package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 2.7.2: the hero shelf guard arithmetic (MainActivity.heroFits), plain JUnit like TileFitTest. */
public class HeroShelfTest {

  private static final float D = 2f;              // 1080p TV: 2 px per dp, so the margin is 16 px

  @Test public void fitsWithNoRows() {
    assertTrue(MainActivity.heroFits(100f, 0f, D));
    assertTrue(MainActivity.heroFits(0f, 0f, D));
  }

  @Test public void exactlyAtTheMarginFits() {
    assertTrue(MainActivity.heroFits(216f, 200f, D));   // 200 + 8dp at density 2
  }

  @Test public void onePixelInsideTheMarginHides() {
    assertFalse(MainActivity.heroFits(215f, 200f, D));
  }

  @Test public void bothRowsVisibleHidesTheShelf() {
    // Recent + continue rows together push the bottom edge well past where the shelf would sit.
    assertFalse(MainActivity.heroFits(300f, 420f, D));
    // The same shelf fits again once the rows vanish.
    assertTrue(MainActivity.heroFits(300f, 0f, D));
  }
}
