# Components and joints
> Grouping bodies into parts, designs made of other designs, and parts that move.

## Components

A component is a group of bodies that belong together, like the lid of a box. In the [parts list](02-the-screen.md#the-parts-list), the menu beside a body has **Into a new component…** and **Into** each component there is already, and **Out of** to take it out again. The parts list shows bodies under their component, and you can [export](14-files.md#exporting) a whole component.

The eye beside a component's name shows or hides all its bodies at once. Its menu has **Put new bodies here**. Until you turn it off again, every body a step makes goes into that component. It lasts until you close the design. To start one before it has any bodies, tap **New component…** under the list and name it. New bodies go into it from then on.

## Designs made of other designs

**Insert a design** under **Create** builds another of your designs into this one as a component, named after its file. Look under **Bring in** on the large toolbar. It lists the designs in your [projects folder](14-files.md#keeping-designs-in-sync), and **From a file…** takes one from anywhere. You can insert the same one more than once.

A design keeps a copy of each one it has in it, so it still opens anywhere. When you open it from the projects folder, the copies are brought up to date from their files, and **Update inserted ones** does it while it's open. Change the box's own design and every design with that box in it follows.

Only the bodies shown in the inserted design come in. Its step's **Move x**, **Move y** and **Move z** move it. To put it in place against another part, use a joint.

## Bill of materials

**Bill of materials**, under **Inspect**, lists each component, each ungrouped body and the screws, nuts and washers made with [Fastener](05-changing-solids.md#fastener), with how many there are, their size and volume. Copies of the same inserted design count as one line. **Copy the list** copies it as text for a spreadsheet.

**Explode** below it draws the components apart, out from the middle of them all, to see how they go together. It only changes the view.

## Joints

A joint says how one component sits on another and how it can move. For a [hinged lid](19-hinged-lid.md), first put the lid and the box in [separate components](10-components-and-joints.md#components).

1. Start **Joint** under **Modify**.
2. Under **Moving**, choose the lid. Under **Joined to**, choose the box, or **In place** to hold the joint where it is.
3. Choose **Turn**. Pick a straight edge along the hinge or the cylindrical face of the pin. **Use an axis** clears that pick so you can choose X, Y or Z through the origin.
4. Move the slider to check the swing. Set **Turned** to the angle you want and choose **Done**.

To move it again later, open the joint's step and use the slider. Rigid joints keep components together when you move the one they're held to.

- **Rigid** fixes the parts together. **Slide** moves along an axis and **Both** slides and turns about the same axis.
- **Planar** slides in two directions across a flat face and turns on it. Pick the face to slide on.
- **Ball** turns about X, Y and Z. Pick a ball, a round edge or a flat face for the centre, or leave it at the origin.
- For a pin in a slot, use **Slot** round the pin, set **Slot angle** to the way the slot runs and limit the slide to the length of the slot.

### Limits

Turn on **Turn limits** or **Slide limits** and give the lowest and highest it can go. The slider then stops there, and a number past them is held at the limit.

### Gears

A **Turn** joint can be geared to an earlier Turn joint. Under **Geared to**, pick the one it follows. Turning that one then turns this one too. With **Ratio from the teeth** on, and both components holding a gear made with [Gear](04-making-solids.md#gear), it turns by the teeth of the other gear over the teeth of its own, the other way round, as meshed gears do. Turn it off to give your own **Ratio**. A negative ratio turns it the other way. The joint's own turn is added on, which helps line the teeth up.

### Motion study

Open a joint and turn on **Motion study**. **Play** moves the first slider through its range, including both ends. Set limits to shorten the travel. Geared joints follow as they do when you drag the slider. **Reverse** starts at the other end and **Loop** repeats the movement.

**Stop on collision** holds the first position where two visible bodies overlap by more than 0.1 mm³. Tap **Stop** to return to the joint's own setting. The check can miss a collision between positions. Increase **Steps** to check more often. To check a small gap at a particular angle, set the joint to that angle, choose **Done** and check [Clearance](11-checking-a-part.md#clearance).

**Save animation** writes a moving isometric line drawing of the visible solids as an SVG you can open in a browser. Each position lasts 80 ms. A collision stops the export if checking is on.

### Cam follower

For a slide driven by an eccentric round cam, make the cam's **Turn** joint first. In the **Slide** joint, pick that turn under **Cam follower** and set **Lift** to twice the offset of the cam's centre. The follower starts at the slider setting, reaches full lift after half a turn and returns after a whole turn. Use a negative lift to move the other way. Slide limits still apply.
