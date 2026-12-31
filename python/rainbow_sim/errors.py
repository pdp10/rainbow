"""Exception hierarchy for the Rainbow Python SDK."""


class RainbowCliError(RuntimeError):
    """Raised when the underlying Rainbow headless JVM reports an error."""
