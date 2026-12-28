Win-FG from https://github.com/The412Banner/win-fg (MIT, commit in UPSTREAM_COMMIT), with `shim.cpp` added
so the launcher can use it without Android loading it as a layer. Changes to `src/`: unprefixed exports removed
from `layer.cpp`, swapchain usage limited to what the surface supports, logs also printed to stdout.
