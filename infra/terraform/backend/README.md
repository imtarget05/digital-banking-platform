# Remote state bootstrap

The backend example is a template only. Creating state storage costs money and is not automated here. After approval, use a dedicated storage account with blob versioning/soft delete, restricted access, Entra authentication and separate state keys. Keep account keys and state files out of Git.
