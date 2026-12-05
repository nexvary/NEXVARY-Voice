"""Offscreen Qt tests with simulated diagnostics, not microphone hardware tests."""
import os
os.environ.setdefault('QT_QPA_PLATFORM','offscreen')
import time
from types import SimpleNamespace
from unittest.mock import Mock, sentinel
import pytest
pytest.importorskip('PySide6')
from PySide6.QtWidgets import QApplication, QMessageBox
from PySide6.QtCore import QTimer
from voice_engine.setup_wizard import SetupDialog,SetupTask
from voice_engine.desktop_app import VoiceWindow

@pytest.fixture(scope='module')
def app(): return QApplication.instance() or QApplication([])


def test_ui_responsive_while_audit_worker_runs(app,monkeypatch):
    from voice_engine import desktop_setup
    monkeypatch.setattr(desktop_setup,'detect',lambda:(time.sleep(.18),{})[1])
    worker=SetupTask('audit'); ticks=[]
    timer=QTimer();timer.setInterval(10);timer.timeout.connect(lambda:ticks.append(1));timer.start()
    worker.start()
    while worker.isRunning(): app.processEvents();time.sleep(.002)
    app.processEvents();timer.stop()
    assert len(ticks)>5
    worker.wait()


def test_failed_install_does_not_display_fake_completion(app):
    dialog=SetupDialog(audit=False)
    dialog._result={'previous_audit':True}
    dialog.progress.setRange(0,0)
    worker=SetupTask('all')
    dialog._outcome(False);dialog._finished(worker)
    assert dialog.progress.value()!=100
    assert 'لم تكتمل' in dialog.log.toPlainText()
    dialog.close()


def test_nine_pages_back_and_secret_redaction(app):
    window=VoiceWindow()
    assert window.stack.count()==9
    window._set_page(3);window._set_page(6);window._back()
    assert window.stack.currentIndex()==3
    window.secret.setText('secret-example')
    window._set_status('Bearer secret-example',False)
    assert 'secret-example' not in window.operation_log.toPlainText()
    window.close()


def test_phone_bridge_start_requires_desktop_consent(monkeypatch):
    from voice_engine import desktop_app, phone_bridge

    question = Mock(side_effect=[QMessageBox.No, QMessageBox.Yes])
    monkeypatch.setattr(desktop_app, "QMessageBox", SimpleNamespace(question=question, Yes=QMessageBox.Yes))
    bridge = Mock()
    bridge.start.return_value = bridge
    bridge.qr.return_value = sentinel.qr
    factory = Mock(return_value=bridge)
    monkeypatch.setattr(phone_bridge, "PhoneBridge", factory)

    window = SimpleNamespace(
        _phone_busy=False,
        phone_bridge=None,
        phone_network=Mock(),
        phone_start=Mock(),
        engine_manager=Mock(),
        _task=Mock(),
    )
    window.phone_network.currentData.return_value = sentinel.selected_interface

    VoiceWindow._pair_phone(window)
    assert not window._phone_busy
    assert window.phone_bridge is None
    window._task.assert_not_called()
    window.engine_manager.start.assert_not_called()
    factory.assert_not_called()

    VoiceWindow._pair_phone(window)
    assert question.call_count == 2
    window._task.assert_called_once()
    window.engine_manager.start.assert_not_called()
    factory.assert_not_called()
    start, _ = window._task.call_args.args
    assert start() is sentinel.qr
    window.engine_manager.start.assert_called_once_with()
    factory.assert_called_once_with(sentinel.selected_interface)
    bridge.start.assert_called_once_with()
    bridge.qr.assert_called_once_with()
