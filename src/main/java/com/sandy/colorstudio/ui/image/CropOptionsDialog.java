package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.ui.image.CropRatios.Ratio ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JDialog ;
import javax.swing.JLabel ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.JTable ;
import javax.swing.KeyStroke ;
import javax.swing.ListSelectionModel ;
import javax.swing.SwingUtilities ;
import javax.swing.table.AbstractTableModel ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.event.KeyEvent ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * Crop options…: the crop tool's preset aspect ratios, as a table of name,
 * width and height that can be edited in place, with Add, Remove, Move up /
 * down and Restore defaults. OK keeps the list (as app preferences, by the
 * caller); Cancel leaves it as it was.
 */
public final class CropOptionsDialog extends JDialog {

    private final List<Ratio> rows ;
    private final RatioTable  tableModel = new RatioTable() ;
    private final JTable      table      = new JTable( tableModel ) ;
    private List<Ratio>       result ;

    private CropOptionsDialog( Component over, List<Ratio> current ) {
        super( SwingUtilities.getWindowAncestor( over ), "Crop options", ModalityType.APPLICATION_MODAL ) ;
        rows = new ArrayList<>( current ) ;

        table.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;
        table.putClientProperty( "terminateEditOnFocusLost", Boolean.TRUE ) ;
        table.getColumnModel().getColumn( 0 ).setPreferredWidth( 160 ) ;
        table.getColumnModel().getColumn( 1 ).setPreferredWidth( 70 ) ;
        table.getColumnModel().getColumn( 2 ).setPreferredWidth( 70 ) ;
        table.getColumnModel().getColumn( 3 ).setPreferredWidth( 70 ) ;
        JScrollPane scroll = new JScrollPane( table ) ;
        scroll.setPreferredSize( new Dimension( 400, 260 ) ) ;

        JButton add      = new JButton( "Add" ) ;
        JButton remove   = new JButton( "Remove" ) ;
        JButton up       = new JButton( "Move up" ) ;
        JButton down     = new JButton( "Move down" ) ;
        JButton defaults = new JButton( "Restore defaults" ) ;
        add.addActionListener( e -> addRatio() ) ;
        remove.addActionListener( e -> removeRatio() ) ;
        up.addActionListener( e -> move( -1 ) ) ;
        down.addActionListener( e -> move( +1 ) ) ;
        defaults.addActionListener( e -> {
            stopEditing() ;
            rows.clear() ;
            rows.addAll( CropRatios.DEFAULTS ) ;
            tableModel.fireTableDataChanged() ;
        } ) ;
        JPanel side = new JPanel() ;
        side.setLayout( new BoxLayout( side, BoxLayout.Y_AXIS ) ) ;
        for( JButton b : List.of( add, remove, up, down, defaults ) ) {
            b.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
            b.setMaximumSize( new Dimension( Integer.MAX_VALUE, b.getPreferredSize().height ) ) ;
            side.add( b ) ;
            side.add( Box.createVerticalStrut( 4 ) ) ;
        }
        table.getSelectionModel().addListSelectionListener( e -> {
            int i = table.getSelectedRow() ;
            remove.setEnabled( i >= 0 ) ;
            up    .setEnabled( i > 0 ) ;
            down  .setEnabled( i >= 0 && i < rows.size() - 1 ) ;
        } ) ;
        remove.setEnabled( false ) ;
        up    .setEnabled( false ) ;
        down  .setEnabled( false ) ;

        JLabel hint = new JLabel( "<html>Width and height give the shape, e.g. 4 and 3; the crop tool can also turn a "
                                  + "ratio on its side. Edit a cell to change it.</html>" ) ;
        hint.putClientProperty( com.formdev.flatlaf.FlatClientProperties.STYLE_CLASS, "small" ) ;
        hint.setBorder( BorderFactory.createEmptyBorder( 0, 0, 8, 0 ) ) ;

        JPanel centre = new JPanel( new BorderLayout( 8, 0 ) ) ;
        centre.setBorder( BorderFactory.createEmptyBorder( 12, 12, 6, 12 ) ) ;
        centre.add( hint, BorderLayout.NORTH ) ;
        centre.add( scroll, BorderLayout.CENTER ) ;
        centre.add( side, BorderLayout.EAST ) ;

        JButton ok     = new JButton( "OK" ) ;
        JButton cancel = new JButton( "Cancel" ) ;
        ok.addActionListener( e -> {
            stopEditing() ;
            if( rows.isEmpty() ) {
                JOptionPane.showMessageDialog( this, "Keep at least one ratio (Free is always there as well).",
                                               "Crop options", JOptionPane.WARNING_MESSAGE ) ;
                return ;
            }
            result = List.copyOf( rows ) ;
            dispose() ;
        } ) ;
        cancel.addActionListener( e -> dispose() ) ;
        getRootPane().registerKeyboardAction( e -> dispose(), KeyStroke.getKeyStroke( KeyEvent.VK_ESCAPE, 0 ),
                                              JComponent.WHEN_IN_FOCUSED_WINDOW ) ;
        JPanel buttons = new JPanel( new FlowLayout( FlowLayout.RIGHT ) ) ;
        buttons.setBorder( BorderFactory.createEmptyBorder( 0, 8, 8, 8 ) ) ;
        buttons.add( cancel ) ;
        buttons.add( ok ) ;
        getRootPane().setDefaultButton( ok ) ;

        getContentPane().setLayout( new BorderLayout() ) ;
        getContentPane().add( centre, BorderLayout.CENTER ) ;
        getContentPane().add( buttons, BorderLayout.SOUTH ) ;
        pack() ;
        setLocationRelativeTo( over ) ;
    }

    /** Shows the dialog; returns the new list of ratios, or null if cancelled. */
    public static List<Ratio> show( Component over, List<Ratio> current ) {
        CropOptionsDialog d = new CropOptionsDialog( over, current ) ;
        d.setVisible( true ) ;
        return d.result ;
    }

    private void stopEditing() {
        if( table.isEditing() ) table.getCellEditor().stopCellEditing() ;
    }

    private void addRatio() {
        stopEditing() ;
        rows.add( new Ratio( 1, 1 ) ) ;
        int i = rows.size() - 1 ;
        tableModel.fireTableRowsInserted( i, i ) ;
        table.setRowSelectionInterval( i, i ) ;
        table.scrollRectToVisible( table.getCellRect( i, 0, true ) ) ;
        table.editCellAt( i, 1 ) ;
        Component editor = table.getEditorComponent() ;
        if( editor != null ) editor.requestFocusInWindow() ;
    }

    private void removeRatio() {
        stopEditing() ;
        int i = table.getSelectedRow() ;
        if( i < 0 ) return ;
        rows.remove( i ) ;
        tableModel.fireTableRowsDeleted( i, i ) ;
        if( !rows.isEmpty() ) {
            int j = Math.min( i, rows.size() - 1 ) ;
            table.setRowSelectionInterval( j, j ) ;
        }
    }

    private void move( int by ) {
        stopEditing() ;
        int i = table.getSelectedRow(), j = i + by ;
        if( i < 0 || j < 0 || j >= rows.size() ) return ;
        rows.add( j, rows.remove( i ) ) ;
        tableModel.fireTableDataChanged() ;
        table.setRowSelectionInterval( j, j ) ;
    }

    /** Name, width, height (editable), and the shape as a number (shown only). */
    private final class RatioTable extends AbstractTableModel {

        private final String[] columns = { "Name", "Width", "Height", "W ÷ H" } ;

        @Override public int getRowCount()                 { return rows.size() ; }
        @Override public int getColumnCount()              { return columns.length ; }
        @Override public String getColumnName( int c )     { return columns[c] ; }
        @Override public boolean isCellEditable( int r, int c ) { return c < 3 ; }

        @Override
        public Class<?> getColumnClass( int c ) {
            return c == 1 || c == 2 ? Integer.class : String.class ;
        }

        @Override
        public Object getValueAt( int r, int c ) {
            Ratio x = rows.get( r ) ;
            return switch( c ) {
                case 0  -> x.name() ;
                case 1  -> x.width() ;
                case 2  -> x.height() ;
                default -> CropRatios.decimal( x.value() ) ;
            } ;
        }

        @Override
        public void setValueAt( Object v, int r, int c ) {
            Ratio x = rows.get( r ) ;
            boolean autoName = x.name().equals( x.proportions() ) ;   // a name that just repeats the numbers follows them
            try {
                Ratio y = switch( c ) {
                    case 0  -> new Ratio( (String) v, x.width(), x.height() ) ;
                    case 1  -> new Ratio( autoName ? null : x.name(), (Integer) v, x.height() ) ;
                    default -> new Ratio( autoName ? null : x.name(), x.width(), (Integer) v ) ;
                } ;
                rows.set( r, y ) ;
                fireTableRowsUpdated( r, r ) ;
            }
            catch( IllegalArgumentException | NullPointerException e ) {
                SwingUtilities.invokeLater( () -> JOptionPane.showMessageDialog( CropOptionsDialog.this,
                        "Width and height must be whole numbers from 1 to " + Ratio.MAX + ".",
                        "Crop options", JOptionPane.WARNING_MESSAGE ) ) ;
            }
        }
    }
}
