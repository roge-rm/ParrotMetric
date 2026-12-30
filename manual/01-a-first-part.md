# A first part
> A plate with a hole and rounded corners, from start to finish.

Make a plate 60 × 40 mm and 5 mm thick. Then change the width and watch the hole stay in the centre.

[Open the finished plate](examples/plate.pmet)

## Starting

To make your own, choose **New design** on the start screen. On a phone, tap a group such as **Create** along the bottom to see its tools. On a [large screen](02-the-screen.md#two-layouts), look for the tool in the top bar. With a mouse, click where the manual says to tap. A tick in a tool panel means **Done**.

## A sketch

1. Tap **Sketch**, then **Top**. The view turns to look straight down.
2. Choose **Rectangle** and **From the centre**. Tap the origin where the axes cross, then tap above and to the right for a corner.
3. Set **Width** to `60` and **Height** to `40`. Tap **Set**. The dashed diagonal keeps the rectangle centred.
4. Choose **Circle** and **Centre**. Tap the origin again, then tap a little to the right to place the circle. Set **Diameter** to `8` and tap **Set**.
5. Tap **Finish**.

![Pick the area between the rectangle and the circle. The plate on the right has its four upright edges rounded.](illustrations/plate.svg)

## A solid

1. Tap inside the rectangle, outside the circle. If the little disc lights up, tap it again to drop it.
2. Choose **Create**, then [Extrude](04-making-solids.md#extrude). Leave **New body** selected.
3. Set **Distance** to `5` and tap **Done**. Turn the view with one finger or drag with the right mouse button. You should see through the plate.

## Rounding the corners

1. Pick the four short upright edges, one at each corner. Turn the view to reach the one at the back. With a mouse, hold **Shift** as you add each edge.
2. Choose **Modify**, then **Fillet**. Check that four edges are picked.
3. Set **Radius** to `4` and tap **Done**. The corners round off when you finish.

## Changing your mind

Find **Sketch 1** in the [history](02-the-screen.md#the-history), along the bottom on a phone or down the left on a large screen. Tap it, or double-click its row with a mouse. Tap the `60` dimension and change it to `80`. Set the size and tap **Finish**. The extrude and fillet rebuild on the longer plate.

If the hole moved to one side, open the sketch again and check that the circle's centre snapped to the origin. See [constraints](03-sketching.md#constraints).

## Saving and printing

**Continue** on the start screen picks up the design you've been working on. To keep a named copy with all its steps, choose **Save as…** in the menu under the parrot. To print it, choose [Export…](14-files.md#exporting) in the same menu and pick STL or 3MF.

Try a [project box](17-project-box.md) next to make two parts that fit together.
