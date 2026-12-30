# Parameters and configurations
> Named sizes, and versions of a part.

## Parameters

Choose **Parameters** under **Inspect**. Give a size a name here so you can use it in several places. For example, make the inside width of a box follow its outside width and wall thickness.

1. Choose **Add a parameter** and name it `width`. Set its value to `80`.
2. Add `wall` and set it to `2`.
3. Add `inside` and set it to `width-2*wall`. This gives 76 mm.
4. Use `inside` as a [sketch dimension](03-sketching.md#dimensions). Change `wall` to `3` in the table and the dimension becomes 74 mm.

Put each name above any parameter that uses it. Names can contain letters, digits and underscores. Start with a letter or underscore. Upper and lower case matter. Names like `mm`, `cm`, `m`, `in` and `deg` are reserved for units.

### Expressions and units

Use parentheses and `+`, `-`, `*` and `/` for arithmetic. Lengths are in millimetres and angles in degrees. For instance, type `2.5cm` for 25 mm or `(3/8)in` for three eighths of an inch. On the number pad tap **abc** to enter names and units.

### Spreadsheets

**Save as CSV** saves the table as a CSV file with each parameter's name, expression and value, to keep or change in a spreadsheet. **Read CSV** reads one back: parameters with the same name take its expression, and new names are added. A row with no expression takes its value. The first row can be a heading, and the cells can be split by commas or semicolons.

## Configurations

A configuration keeps a set of parameter values and which steps are turned off, under a name. Use them for versions of a part, like a small and a large size, or with and without a lid.

At the top of the table, **Save as a configuration** keeps these settings under a name. Try saving a small box, increasing its width, then using **Save as new** to keep the large one. Choose either name to switch sizes.

**Update** saves changes back to the selected configuration. The delete button beside the configuration names removes the selected one. For a copy of the whole design at a particular stage, [keep a version](14-files.md#versions).
