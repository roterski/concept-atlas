ai/motivation.md
ai/concept-atlas_initial_spec.md

I want this to function similar way as https://github.com/roterski/html-channel works together with https://github.com/roterski/ai-behaviors

html-channel provides conventions, examples and small http server ai-behavor html tag calls it with some prompt wrapping

concept-atlas should work the same way - it provides viewer, code, tools etc and instructions how to build a concept map and then it should work together with html-channel server:
LLM produces concept map, feeds it into concept-atlas viewer hosted by html-channel server, once user interacts with it (or tells LLM 'done') html-channel server sends  user input back to the LLM
ai-behavior wraps it so it could be used used with #atlas tag
