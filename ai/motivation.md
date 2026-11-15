# Concept Atlas: Motivation

> Machines now produce information faster than people can understand it. Concept Atlas uses the same machines to close that gap.

## The moment

- The amount of information we have to process keeps growing. With LLMs it has become effectively endless: any question returns pages, instantly.
- Producing information now scales. Understanding it does not. Human working memory holds the same few chunks it always has.
- The bottleneck has moved from *finding* information to *understanding* it.
- Linear text is still a good tool. It just wasn't designed for this volume. What we need is an adaptation: ways of shaping information to fit how minds take it in.
- The technology that creates the flood can also shape it. LLMs can restructure, compress and re-represent ideas at a speed and scale no human editor can match.

## The three axes of comprehension

Concept Atlas is built on one model of how understanding works:

- **Compression** says how much fits in each working-memory slot.
- **Level** says where you are in the hierarchy.
- **Representation** says what shape the content takes.

### Compression

- **Ratio:** how much detail one chunk stands for.
- **Lossiness:** what gets thrown away. Abstraction is lossy on purpose; the question is whether the right parts were kept.
- **Unpackability:** whether the chunk can be expanded back into detail. An expert's chunk unpacks on demand. A novice's jargon is an empty chunk, a label with nothing behind it.
- **Basis:** the pattern something was compressed by. Similarity gives categories, mechanism gives causal models, sequence gives procedures. The same material can be compressed in very different ways.

### Level

Level is not one ladder but several:

- **Part–whole:** car → engine → piston.
- **Kind:** vehicle → car → Corolla.
- **Purpose:** up asks *why*, down asks *how*.
- **Time scale:** milliseconds → days → years.

*Scope* (how much territory is covered) and *resolution* (how much detail per unit) are separate controls, though both get called "zoom".

### Representation

- **Modality:** verbal, visual-spatial, symbolic, motor, narrative.
- **Structure:** list, tree, graph, table, timeline, space.
- **What it makes explicit:** every format brings some relations forward and hides others.
- **What it makes cheap:** algebra makes rearranging cheap, diagrams make seeing relations cheap, stories make following cause and sequence cheap.

### How they compare

| Axis | Buys you | Typical failure |
| --- | --- | --- |
| Compression | capacity | the wrong detail dropped, or an empty chunk |
| Level | relevance | stuck at the wrong altitude (bikeshedding or hand-waving) |
| Representation | cheap operations | the format hides the key relation, so you stay stuck |

### How they compose

The three axes form a cycle:

- **Compression builds levels.** Each level compresses the one below it. The hierarchy is a ladder made of compressions.
- **Representation enables compression.** You can only compress the patterns your format makes visible. A Fourier transform turns a noisy signal into a few frequency spikes. Planetary orbits need piles of epicycles with the Earth at the centre, and become simple ellipses with the Sun there. A new format reveals a pattern you can compress.
- **Each level needs its own format.** Architecture fits a diagram and implementation fits code. Strategy fits a narrative and execution fits a checklist. Using one format for every level fails silently.

> Re-represent → spot a pattern → compress → a new level appears → find its best format → repeat.
>
> That cycle is a working definition of understanding.

### Three moves

Every act of thinking combines all three axes. In practice there are three moves:

- **Overwhelmed?** Chunk, or zoom out.
- **Vague?** Unpack, or zoom in.
- **Stuck?** Translate: the same content in a different format.

Translation is the most underused, because the instinct is to push harder at the same level rather than change the format. Concept Atlas makes all three moves one step away, translation included.

## Principles

1. **Comprehension is the scarce resource.** Optimize for understanding per unit of attention, not information per answer.
2. **Respect the limit.** Working memory holds about four chunks. Design around that limit, never against it.
3. **Understanding is navigation.** To understand something is to be able to move through it: up to *why*, down to *how*, across to *what else*.
4. **Compress, but keep it unpackable.** Every summary should open back into its detail. A chunk that can't be unpacked is only a label.
5. **Choose the level deliberately.** The same idea exists at many altitudes. Each moment of understanding needs the right one.
6. **Offer more than one representation.** A diagram, an analogy, an example and a formula each reveal different things. Different minds need different doors at different moments.
7. **Let the structure hold the context.** The map remembers where you are, so your mind doesn't have to.
8. **Let the reader lead.** Detail comes on demand, and the reader decides where to go deeper.
9. **Grow where the questions are.** Comprehension is iterative. Each question shows where understanding needs more support.
10. **Spend machine effort to save human attention.** Do the work up front, so every move feels instant.

## Aims

- Make any complex concept graspable at the depth a person needs, and no deeper.
- Turn LLM output from streams into structures: maps you can walk, not text you scroll past.
- Make the three moves of understanding as natural as scrolling. *Zoom* changes the level, *chunk* changes the compression, *translate* changes the format.
- Make understanding cumulative and shareable, so a map grows with every question and can be handed to someone else.
- Start as a tool I reach for myself. Grow into a medium for thinking that keeps pace with the information we face.
