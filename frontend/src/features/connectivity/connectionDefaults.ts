export function connectionDefaults(development: boolean) {
  const usb = development && import.meta.env.DEV ? 'http://127.0.0.1:10000' : 'https://127.0.0.1:8444'
  return { pairingBaseUrl: usb, usbBaseUrl: usb }
}
