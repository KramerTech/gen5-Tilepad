package com.tilepad.tweakcore;

import java.io.IOException;

/** A command ran to completion but returned a nonzero exit code. */
final class CommandFailure extends IOException {
    final int code;
    final String output;

    CommandFailure(int code, String output) {
        super("Command failed (" + code + "): " + output);
        this.code = code;
        this.output = output;
    }
}
