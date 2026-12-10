# RECOVERY RESEARCH

Device: Huawei E5576-322. Goal: know what can bring the router back if a write goes wrong, before
any write is enabled.

## 1. Options

| Option | Level | Detail | Needs |
|---|---|---|---|
| WebUI settings reset | `CONFIRMED_IN_SOURCE` | `POST /api/device/restore` resets settings. It is not a firmware restore and does not repair a bad flash. | Login |
| Hardware reset button | `PARTIALLY_CONFIRMED` | A long press resets settings on this family. It cannot restore a firmware partition. | Physical access |
| Stock firmware update over Wi-Fi | `NOT_ESTABLISHED` | No confirmed upload endpoint for E5576-322. | WebUI source, captured request |
| Recovery / download mode over USB | `NOT_ESTABLISHED` | Not confirmed for this model. The user has no PC and no programmer. | Device documentation or a confirmed boot mode |
| Bootloader / fastboot | `UNSUPPORTED` | No confirmed access, and the task forbids bypassing the bootloader. | — |
| Full memory dump restore | `UNSUPPORTED` | No dump, no writer, no confirmed layout. | — |
| Service centre | `CONFIRMED_IN_SOURCE` (as an option) | The only guaranteed path if a flash is damaged. | Huawei service |

## 2. Rules before any write

1. A recovery path must be confirmed for **this model**, not for the family.
2. The file format and the model check must be confirmed.
3. The user must see the exact effect, the loss of connection and the risk.
4. The app must verify the result after the operation and report a failure honestly.
5. No signature bypass, no bootloader change, no unknown write request.

## 3. Current state in the app

- The Firmware Manager has a "Восстановление" card with the options above and no action buttons.
- The Backup screen has a fixed block: restore is not connected, with the reason.
- `installAllowed` is always `false` in the compatibility evaluator.
- The transfer button is disabled and says why.

## 4. What would change this document

- A confirmed description of a recovery mode for E5576-322.
- A captured stock update that shows the transfer, the check and the reboot.
- A router log after a failed update.

Without these, the app must not offer a write.
