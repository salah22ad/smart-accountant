package com.hpp.accountantpro.utils;

import android.hardware.usb.*;
import java.io.IOException;

final class UsbPrinter {
    final UsbDevice device;
    final UsbInterface channel;
    final UsbEndpoint output;

    private UsbPrinter(UsbDevice device, UsbInterface channel, UsbEndpoint output) {
        this.device = device;
        this.channel = channel;
        this.output = output;
    }

    String id() {
        return device.getVendorId() + ":" + device.getProductId() + ":" + device.getDeviceName();
    }

    static UsbPrinter find(UsbDevice device) {
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface channel = device.getInterface(i);
            if (channel.getInterfaceClass() != UsbConstants.USB_CLASS_PRINTER) continue;
            for (int j = 0; j < channel.getEndpointCount(); j++) {
                UsbEndpoint endpoint = channel.getEndpoint(j);
                if (endpoint.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK
                        && endpoint.getDirection() == UsbConstants.USB_DIR_OUT)
                    return new UsbPrinter(device, channel, endpoint);
            }
        }
        return null;
    }

    static UsbPrinter authorized(UsbManager manager, String id) {
        if (manager != null) for (UsbDevice device : manager.getDeviceList().values()) {
            UsbPrinter printer = find(device);
            if (printer != null && printer.id().equals(id) && manager.hasPermission(device)) return printer;
        }
        return null;
    }

    void send(UsbManager manager, byte[] data) throws IOException {
        UsbDeviceConnection connection = manager.openDevice(device);
        if (connection == null) throw new IOException("USB");
        try {
            if (!connection.claimInterface(channel, true)) throw new IOException("USB");
            try {
                for (int offset = 0; offset < data.length;) {
                    int sent = connection.bulkTransfer(output, data, offset, Math.min(8192, data.length - offset), 8000);
                    if (sent <= 0) throw new java.io.InterruptedIOException("USB");
                    offset += sent;
                }
            } finally {
                connection.releaseInterface(channel);
            }
        } finally {
            connection.close();
        }
    }
}
