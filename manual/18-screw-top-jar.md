# A screw-top jar
> Revolve a profile, hollow out the jar and cut matching threads in the neck and cap.

[Open the screw-top jar](examples/jar.pmet)

The example opens with the cap on. Choose [Section](11-checking-a-part.md#section) under **Inspect** and cut the view through the centre on the **Front** plane. Zoom in on the neck to see how the two threads fit.

## Draw half the jar

Start a new design and choose **Sketch**, then **Front**. The vertical axis will run through the middle of the jar. Draw only the right half.

![The outline runs from the axis to the outside of the jar, up to the shoulder, in to the neck and back to the axis. The cap is shown lifted to expose the thread.](illustrations/jar.svg)

1. Choose **Line** and start at the origin. Draw horizontally to the right, enter `30` for **Length** and tap **Set**. That's half the diameter.
2. Draw straight up `50` to the shoulder. Watch for the upright snap and set the length as before.
3. Zoom in on the end. Draw left `3`, then up `12`. Set each length before drawing the next line.
4. Draw left `27` to the vertical axis. Close the outline by tapping the origin, then choose **Finish**.

## Form the neck

1. Pick inside the outline. Choose [Revolve](04-making-solids.md#revolve) under **Create**, then **Y axis**, `360` degrees and **New body**. Choose **Done**.
2. Pick the top disc and choose **Shell** under **Modify**. Set **Walls** to `3` and choose **Done**.
3. Pick the curved outside of the short neck. Choose [Thread](05-changing-solids.md#holes-and-threads) under **Modify**. Leave **Only draw it** off, set **Pitch** to `3` and **Clearance** to `0`. Note the suggested hole diameter of `50.8` mm and choose **Done**.

## Fit the cap

1. Pick the flat ring at the shoulder, just below the thread. Choose **Cylinder** under **Create**. Use **The face**, diameter `60`, height `14` and both centre coordinates `0`. Choose **New body**, then **Done**.
2. In the [parts list](02-the-screen.md#the-parts-list), rename the first body Jar and the second Cap. Hide Jar with its eye and turn the view to look under Cap.
3. Pick the underside of Cap and choose **Sketch**. Draw a circle at the origin with diameter `50.8`. Choose **Finish**.
4. Pick inside the circle and choose **Extrude**. Set **Distance** to `12`, choose **Cut** and select **Cap** under **Changes**. Choose **Done**. The cap has a 2 mm roof.
5. Pick the curved wall inside the recess. Choose **Thread** again with **Only draw it** off. Use the same pitch of `3` and set **Clearance** to `0.3`. Choose **Done** and show Jar again.

If the threads look too far apart in section, check the circle in the second sketch. A 54 mm hole leaves no material for the ridges to grip the neck. Start with the hole size from the first **Thread** panel.
