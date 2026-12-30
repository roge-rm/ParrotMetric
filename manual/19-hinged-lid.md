# A hinged lid
> Make a lid swing about the back of a box and stop when it reaches 90 degrees.

[Open the hinged lid](examples/hinge.pmet)

Open **Joint 1** in the [history](02-the-screen.md#the-history) and drag the slider. The front of the lid rises while the back edge stays on the rim. The joint lets you try the movement before you design the pin and hinge barrels.

## Make two components

Start with the [project box](17-project-box.md#hollow-out-the-box) through **Make a separate lid**. Leave off the lip and the move. The two bodies should meet at the rim.

1. In the parts list, open the menu beside the base. Choose **Into a new component…** and name it Base.
2. Repeat for the lid and name its [component](10-components-and-joints.md#components) Lid. Each group should contain one body.
3. Hide Lid with its eye. Turn the view so you can see the back of the box and the top of the rim.

![Pick the outside edge along the back of the rim. The example shows the lid open 65 degrees.](illustrations/hinge.svg)

## Put the hinge on the rim

1. Pick the long outside edge where the back wall meets the top of the rim. Choose **Joint** under **Modify**.
2. Choose **Turn**. Set **Moving** to **Lid** and **Joined to** to **Base**. Check that the panel says **Round the edge picked**.
3. Turn on **Turn limits**. Set **Lowest** to `-90` and **Highest** to `0`. Set **Turned** to `-65` and choose **Done**.
4. Show Lid again. If the lid swings into the box, check that you picked the back edge. For an edge that runs the other way, use limits of `0` and `90` and a turn of `65`.

## Watch it open

Open **Joint 1** again. Slide to `0` to close the lid and to `-90` to stand it upright. Set **Turned** back to `-65`.

Turn on [Motion study](10-components-and-joints.md#motion-study), then **Reverse** so the lid starts closed. Turn on **Stop on collision** and choose **Play**. The lid should swing clear of the rim, then return to its saved angle. Choose **Done** to keep it there.
