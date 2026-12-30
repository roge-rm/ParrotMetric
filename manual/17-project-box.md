# A project box
> Hollow out a box, make its lid and cut a groove to fit the rim.

[Open the project box](examples/box.pmet)

The example has its lid lifted so you can see the lip. To see how it fits, open the menu on **Lift lid** in the [history](02-the-screen.md#the-history) and choose **Turn off**.

## Hollow out the box

1. Start a new design. Choose **Box** under **Create**, in [Shapes](04-making-solids.md#shapes).
2. Set **On** to **Top**. Leave both centre coordinates at `0`. Set **Width** to `100`, **Depth** to `70` and **Height** to `30`, then choose **Done**.
3. Pick the broad top face. Choose **Shell** under **Modify**, set **Walls** to `2` and choose **Done**.

![Remove the top face with Shell. The walls and floor are 2 mm thick. The lid lifts off to show the lip.](illustrations/box.svg)

The opening should measure 96 × 66 mm. If the box opens at the side, undo the shell and pick the top face again.

## Make a separate lid

1. Zoom in and pick the narrow flat rim around the opening. Choose **Box** again. Check that **On** says **The face**.
2. Set **Width** to `100`, **Depth** to `70` and **Height** to `2`. Leave both centre coordinates at `0`.
3. Choose **New body**, then **Done**. In the [parts list](02-the-screen.md#the-parts-list), use **Rename…** beside each body to name the first one Base and the second one Lid.

If there's only one body, edit the second box and change **Join** to **New body**. For a [hinged lid](19-hinged-lid.md), stop here and save a copy.

## Add the lip and groove

1. Hide Lid with its eye in the parts list. Pick the flat rim of Base again.
2. Choose **Lip** under **Modify**. Set **Width** to `1` and **Height** to `1.2`.
3. Under **Groove in**, choose **Lid**. Set **Gap** to `0.2` and choose **Done**. Show Lid again.
4. Pick the top face of Lid and choose **Move** under **Modify**. Check that only Lid will move. Set **Z** to `22`, leave copying off and choose **Done**.

Turn the view to look underneath the lid. You should see a groove all the way round. To check the fit, turn off the move and use [Section](11-checking-a-part.md#section) through the middle of the box. Zoom in where the lid meets the wall.
