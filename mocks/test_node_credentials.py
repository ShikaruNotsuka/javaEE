import unittest
from unittest.mock import patch
from unittest.mock import MagicMock

import balanza
import tracking


class ScaleCredentialTests(unittest.TestCase):
    def test_scale_rejects_missing_or_incorrect_central_key(self):
        with patch.object(balanza, "_SCALE_CLIENT_KEY", "central-secret"):
            missing_status, _ = balanza.handle_query_pesajes({}, False)
            wrong_status, _ = balanza.handle_query_pesajes(
                {}, False, "Central another-secret"
            )

        self.assertEqual(401, missing_status)
        self.assertEqual(401, wrong_status)

    def test_scale_accepts_matching_central_key(self):
        with patch.object(balanza, "_SCALE_CLIENT_KEY", "central-secret"):
            status, payload = balanza.handle_query_pesajes(
                {"licensePlate": ["ATP 1234"]}, False, "Central central-secret"
            )

        self.assertEqual(200, status)
        self.assertEqual("ATP 1234", payload["licensePlate"])

    def test_tracking_status_never_exposes_node_credential(self):
        with patch.dict(tracking.CONFIG, {"nodeCredential": "101.development-secret"}):
            status = tracking.get_status()

        self.assertTrue(status["config"]["hasNodeCredential"])
        self.assertNotIn("nodeCredential", status["config"])

    def test_tracking_sends_node_authorization_without_a_bearer_token(self):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = b'{"accepted":true}'
        response.__enter__.return_value.getcode.return_value = 202
        payload = {
            "tripId": 1,
            "vehicleId": 5,
            "licensePlate": "ATP 1234",
            "peripheralNodeId": 102,
            "latitude": -34.8,
            "longitude": -56.1,
        }
        with patch.dict(tracking.CONFIG, {
            "nodeCredential": "101.development-secret",
            "targetUrl": "http://central.invalid/carga-uy/api/nodos/tracking/posiciones",
            "errorRate": 0,
        }), patch("tracking.urllib.request.urlopen", return_value=response) as urlopen:
            tracking.send_payload_to_central(payload)

        request = urlopen.call_args.args[0]
        self.assertEqual("Node 101.development-secret", request.get_header("Authorization"))
        self.assertEqual(101, payload["peripheralNodeId"])



    def test_tracking_uses_the_credential_of_each_truck(self):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = b'{"accepted":true}'
        response.__enter__.return_value.getcode.return_value = 202
        payload = {
            "tripId": 2,
            "vehicleId": 2,
            "licensePlate": "abc1234 ",
            "peripheralNodeId": 101,
            "latitude": -34.5,
            "longitude": -56.2,
        }
        with patch.dict(tracking.CONFIG, {
            "nodeCredential": "101.default-secret",
            "nodeCredentials": tracking._parse_node_credentials("ATP 1234=101.secret-a;ABC1234=102.secret-b"),
            "targetUrl": "http://central.invalid/carga-uy/api/nodos/tracking/posiciones",
            "errorRate": 0,
        }), patch("tracking.urllib.request.urlopen", return_value=response) as urlopen:
            tracking.send_payload_to_central(payload)

        request = urlopen.call_args.args[0]
        self.assertEqual("Node 102.secret-b", request.get_header("Authorization"))
        self.assertEqual(102, payload["peripheralNodeId"])

    def test_tracking_falls_back_to_the_default_credential(self):
        with patch.dict(tracking.CONFIG, {
            "nodeCredential": "101.default-secret",
            "nodeCredentials": tracking._parse_node_credentials("ABC1234=102.secret-b"),
        }):
            self.assertEqual("101.default-secret", tracking._credential_for("ATP 1234"))
            self.assertEqual("102.secret-b", tracking._credential_for("ABC1234"))
            status = tracking.get_status()
        self.assertNotIn("nodeCredentials", status["config"])
        self.assertEqual(["ABC1234"], status["config"]["credentialPlates"])


if __name__ == "__main__":
    unittest.main()
