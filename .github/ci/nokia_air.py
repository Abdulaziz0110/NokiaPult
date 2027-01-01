"""A pretend Nokia C2-01 in the radio of the Android emulator (netsim). It finds the phone, looks for the NokiaPult service
and talks over RFCOMM exactly like NokiaPult.jar does. Needs: pip install bumble
"""
import asyncio, hashlib, threading, urllib.parse

from bumble.core import UUID, PhysicalTransport
from bumble.device import Device, DeviceConfiguration
from bumble.hci import Address
from bumble.pairing import PairingConfig, PairingDelegate
from bumble.rfcomm import Client, find_rfcomm_channel_with_uuid
from bumble.transport import open_transport

SERVICE = '6e6f6b69-6170-6f6c-7400-000000000001'


def sign(pin, nonce, cmd, arg):
    return hashlib.sha1('|'.join((pin, nonce, cmd, arg)).encode()).hexdigest()


class Nokia:
    """Blocking calls for a test script; the radio lives in its own thread."""

    def __init__(self, source=None, sink=None, air='android-netsim'):
        self.loop = asyncio.new_event_loop()
        threading.Thread(target=self.loop.run_forever, daemon=True).start()
        self.air, self.hci, self.link, self.client, self.dlc = air, None, None, None, None
        self.buffer, self.came, self.cut = b'', None, False
        self.call(self._start(source, sink))

    def call(self, work, t=60):
        return asyncio.run_coroutine_threadsafe(asyncio.wait_for(work, t), self.loop).result(t + 5)

    async def _start(self, source, sink):
        if source is None:
            self.hci = await open_transport(self.air)
            source, sink = self.hci.source, self.hci.sink
        config = DeviceConfiguration(name='Nokia C2-01', address=Address('5C:57:C8:00:C2:01'), class_of_device=0x5A0204, classic_enabled=True, le_enabled=False)
        self.device = Device.from_config_with_hci(config, source, sink)
        # an old phone: no secure connections; a Java program asks for a link without a password, so nothing is remembered ("just works", no bonding)
        self.device.classic_sc_enabled = False
        self.device.pairing_config_factory = lambda c: PairingConfig(sc=False, mitm=False, bonding=False, delegate=PairingDelegate(PairingDelegate.IoCapability.NO_OUTPUT_NO_INPUT))
        await self.device.power_on()

    def find(self, seconds=12):
        """Phones that answer a search: {address: name}."""
        async def work():
            seen = {}
            self.device.on('inquiry_result', lambda address, *_: seen.setdefault(address, ''))
            await self.device.start_discovery()
            await asyncio.sleep(seconds)
            await self.device.stop_discovery()
            for a in seen:
                try:
                    seen[a] = await asyncio.wait_for(self.device.request_remote_name(a), 8)
                except Exception as e:
                    seen[a] = '? %r' % e
            return {str(a).split('/')[0]: n for a, n in seen.items()}
        return self.call(work(), seconds + 40)

    def connect(self, address):
        async def work():
            if self.link is None:
                self.link = await self.device.connect(Address(address, Address.PUBLIC_DEVICE_ADDRESS), transport=PhysicalTransport.BR_EDR, timeout=20)
                self.link.on('disconnection', self._gone)
            channel = await find_rfcomm_channel_with_uuid(self.link, UUID(SERVICE))
            if not channel:
                raise LookupError('the phone does not offer the NokiaPult service')
            if not self.link.is_encrypted:
                # since Bluetooth 2.1 everything but the search for services needs an encrypted link, and the caller has to begin with it
                await self.link.authenticate()
                await self.link.encrypt()
            if self.client is None:
                self.client = Client(self.link)
                self.mux = await self.client.start()
            self.buffer, self.came, self.cut = b'', asyncio.Event(), False
            self.dlc = await self.mux.open_dlc(channel)
            self.dlc.sink = self._data
            self.dlc.on('close', self._closed)
            return channel
        return self.call(work())

    def _gone(self, *_):
        self.link = self.client = self.dlc = None
        self._closed()

    def _closed(self, *_):
        self.cut = True
        if self.came:
            self.came.set()

    def _data(self, data):
        self.buffer += data
        self.came.set()

    async def _need(self, ready):
        while not ready():
            if self.cut:
                raise ConnectionError('the phone closed the link')
            self.came.clear()
            await self.came.wait()

    def ask(self, path, t=60):
        """One request on the open link: the answer as text."""
        async def work():
            self.dlc.write(('GET %s\n' % path).encode('ascii'))
            await self._need(lambda: b'\n' in self.buffer)
            head, self.buffer = self.buffer.split(b'\n', 1)
            size = int(head)
            await self._need(lambda: len(self.buffer) >= size)
            body, self.buffer = self.buffer[:size], self.buffer[size:]
            return body.decode('utf-8')
        return self.call(work(), t)

    def code(self):
        a = self.ask('/api/nonce')
        if not a.startswith('OK '):
            raise AssertionError(a)
        return a[3:]

    def list(self, pin):
        n = self.code()
        return self.ask('/api/list?n=%s&s=%s' % (n, sign(pin, n, 'list', '')))

    def run(self, pin, cmd, arg='', t=60):
        n, q = self.code(), lambda s: urllib.parse.quote(s, safe='-_.~')
        return self.ask('/api/run?c=%s&a=%s&n=%s&s=%s' % (cmd, q(arg), n, sign(pin, n, cmd, arg)), t)

    def close(self):
        """The program on the Nokia is closed: first the channel goes, then the link."""
        async def work():
            if self.dlc is not None:
                await self.dlc.disconnect()
            if self.link is not None:
                await self.link.disconnect()
            # without bonding both phones forget the key
            if self.device.keystore is not None:
                await self.device.keystore.delete_all()
            await asyncio.sleep(1)
        self.call(work())
